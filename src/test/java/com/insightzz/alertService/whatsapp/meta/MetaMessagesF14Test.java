package com.insightzz.alertService.whatsapp.meta;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.api.SendResult;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** F14: DPC messages on Meta read like today's Zotoc messages; conveyor unchanged. */
class MetaMessagesF14Test {

    private static final String ALERT_ID = "a-14";
    private static final String PLANT = "UTCL-Baga";
    private static final String PRESSER = "919811112222";

    /** Template texts as submitted (CONTRACTS 9). */
    static final String DPC_DEFECT_ALERT_TEXT = "*DPC DEFECT ALERT*\n\n"
            + "A defect has been detected by the DPC inspection system.\n\n"
            + "====================\n"
            + "*Plant Name:* {{1}}\n"
            + "*Defect Type:* {{2}}\n"
            + "*Defect Side:* {{3}}\n"
            + "*Wheel Number:* {{4}}\n"
            + "*Detection Time:* {{5}}\n"
            + "====================\n"
            + "Please select an action.";

    static final String DPC_DEFECT_REALERT_TEXT = "*Attention Required: Previously Skipped Defect Detected Again*\n"
            + "========================\n"
            + "*Plant Name:* {{1}}\n"
            + "*Asset ID:* {{2}}\n"
            + "*Defect Type:* {{3}}\n"
            + "*Wheel Number:* {{4}}\n"
            + "*Defect Side:* {{5}}\n"
            + "========================\n"
            + "Defect previously skipped by *{{6}}* on *{{7}}* and needs re-inspection";

    // ------------------------------------------------------------ fixtures

    private static Map<String, Object> dpcVars() {
        Map<String, Object> v = new HashMap<>();
        v.put("assetId", 42);
        v.put("plant", PLANT);
        v.put("defectType", "Wheel Missing");
        v.put("defectSide", "Left");
        v.put("wheelNo", 7);
        v.put("time", "13:27");
        v.put("defectImageUrl", "https://img.example.com/42.jpg");
        v.put("alertId", ALERT_ID);
        v.put("skippedBy", "Ravi");
        v.put("skippedDate", "06 Dec 10:00 AM");
        return v;
    }

    private static Notification dpc(NotificationKind kind, Map<String, Object> v) {
        return new Notification(kind, "DPC", PLANT, ALERT_ID, null, v);
    }

    private static Notification ack(String action, String name, String time) {
        Map<String, Object> v = new HashMap<>();
        v.put("action", action);
        v.put("actionSenderName", name);
        v.put("time", time);
        return new Notification(NotificationKind.ACTION_ACK, "DPC", PLANT, ALERT_ID, PRESSER, v);
    }

    /** Placeholders {{n}} in a template text, which must be exactly 1..count. */
    private static int placeholderCount(String template) {
        TreeSet<Integer> found = new TreeSet<>();
        Matcher m = Pattern.compile("\\{\\{(\\d+)}}").matcher(template);
        while (m.find()) {
            found.add(Integer.parseInt(m.group(1)));
        }
        assertThat(found.first()).isEqualTo(1);
        assertThat(found.last()).isEqualTo(found.size());
        return found.size();
    }

    /** Template text with {{n}} replaced by the parameters: shows what the user will read. */
    private static String render(String template, List<String> params) {
        String out = template;
        for (int i = 0; i < params.size(); i++) {
            out = out.replace("{{" + (i + 1) + "}}", params.get(i));
        }
        return out;
    }

    // ------------------------------------------------------------ templates

    @Nested
    @DisplayName("DPC template body parameters (Zotoc order)")
    class Templates {

        @Test
        @DisplayName("dpc_defect_alert, NEW_ALERT: plant, defectType, defectSide, wheelNo, time")
        void newAlertOrder() {
            assertThat(MetaMessages.templateBodyParameters(dpc(NotificationKind.NEW_ALERT, dpcVars())))
                    .containsExactly(PLANT, "Wheel Missing", "Left", "7", "13:27");
        }

        @Test
        @DisplayName("dpc_defect_alert, REMINDER: same 5 params, no title")
        void reminderOrder() {
            assertThat(MetaMessages.templateBodyParameters(dpc(NotificationKind.REMINDER, dpcVars())))
                    .containsExactly(PLANT, "Wheel Missing", "Left", "7", "13:27");
        }

        @Test
        @DisplayName("dpc_defect_realert: plant, assetId, defectType, wheelNo, defectSide, skippedBy, skippedDate")
        void reAlertOrder() {
            assertThat(MetaMessages.templateBodyParameters(dpc(NotificationKind.RE_ALERT_AFTER_SKIP, dpcVars())))
                    .containsExactly(PLANT, "42", "Wheel Missing", "7", "Left", "Ravi", "06 Dec 10:00 AM");
        }

        @Test
        @DisplayName("Parameter count matches the template text's placeholders")
        void countMatchesTemplateText() {
            assertThat(MetaMessages.templateBodyParameters(dpc(NotificationKind.NEW_ALERT, dpcVars())))
                    .hasSize(placeholderCount(DPC_DEFECT_ALERT_TEXT));
            assertThat(MetaMessages.templateBodyParameters(dpc(NotificationKind.REMINDER, dpcVars())))
                    .hasSize(placeholderCount(DPC_DEFECT_ALERT_TEXT));
            assertThat(MetaMessages.templateBodyParameters(dpc(NotificationKind.RE_ALERT_AFTER_SKIP, dpcVars())))
                    .hasSize(placeholderCount(DPC_DEFECT_REALERT_TEXT));
        }

        @Test
        @DisplayName("Rendered texts put each value on its labelled line")
        void renderedTexts() {
            String alert = render(DPC_DEFECT_ALERT_TEXT,
                    MetaMessages.templateBodyParameters(dpc(NotificationKind.NEW_ALERT, dpcVars())));
            assertThat(alert).contains("*Plant Name:* UTCL-Baga\n*Defect Type:* Wheel Missing\n"
                    + "*Defect Side:* Left\n*Wheel Number:* 7\n*Detection Time:* 13:27\n");

            String realert = render(DPC_DEFECT_REALERT_TEXT,
                    MetaMessages.templateBodyParameters(dpc(NotificationKind.RE_ALERT_AFTER_SKIP, dpcVars())));
            assertThat(realert).contains("*Plant Name:* UTCL-Baga\n*Asset ID:* 42\n*Defect Type:* Wheel Missing\n"
                    + "*Wheel Number:* 7\n*Defect Side:* Left\n")
                    .endsWith("skipped by *Ravi* on *06 Dec 10:00 AM* and needs re-inspection");
        }

        @Test
        @DisplayName("Buttons unchanged: 3 quick replies, payloads by index")
        void buttonsUnchanged() {
            assertThat(MetaMessages.buttonPayloads("DPC", ALERT_ID))
                    .containsExactly("DPC|RAISE|a-14", "DPC|SKIP|a-14", "DPC|FALSE|a-14");
        }
    }

    // ------------------------------------------------------------ ACTION_ACK and SKIP_CONFIRMED texts

    @Nested
    @DisplayName("Follow-up texts")
    class Texts {

        @Test
        @DisplayName("ACTION_ACK, False Defect")
        void ackFalseDefect() {
            assertThat(MetaMessages.followUpText(ack("False Defect", "Ravi", "13:30")))
                    .isEqualTo("*Alarm marked false by Ravi*\n13:30\nSent to the Insightzz Vision Team for Review");
        }

        @Test
        @DisplayName("ACTION_ACK, Raise Alarm: two lines")
        void ackRaiseAlarm() {
            assertThat(MetaMessages.followUpText(ack("Raise Alarm", "Ravi", "13:30")))
                    .isEqualTo("*Alarm raised by Ravi*\n13:30");
        }

        @Test
        @DisplayName("ACTION_ACK: name from actionSender.name too; missing values become '-'")
        void ackSenderMapAndMissing() {
            Map<String, Object> v = new HashMap<>();
            v.put("action", " raise  alarm ");
            v.put("actionSender", Map.of("name", "Asha", "empId", PRESSER));
            assertThat(MetaMessages.followUpText(
                    new Notification(NotificationKind.ACTION_ACK, "DPC", PLANT, ALERT_ID, PRESSER, v)))
                    .isEqualTo("*Alarm raised by Asha*\n-");
        }

        @Test
        @DisplayName("ACTION_ACK with another action (Skip Defect, missing): no text")
        void ackOtherAction() {
            assertThat(MetaMessages.followUpText(ack("Skip Defect", "Ravi", "13:30"))).isNull();
            assertThat(MetaMessages.followUpText(ack(null, "Ravi", "13:30"))).isNull();
        }

        @Test
        @DisplayName("ACTION_COMPLETED, DPC, Raise Alarm: fixed two-line text")
        void actionCompletedDpcRaiseAlarm() {
            Map<String, Object> v = completedVars(" raise alarm ");
            assertThat(MetaMessages.followUpText(
                    new Notification(NotificationKind.ACTION_COMPLETED, "DPC", PLANT, ALERT_ID, PRESSER, v)))
                    .isEqualTo("*Alarm raised for 2 minutes*\nAction complete");
        }

        @Test
        @DisplayName("ACTION_COMPLETED, DPC, other actions: old text")
        void actionCompletedDpcOtherActions() {
            for (String action : new String[]{"False Defect", "Skip Defect"}) {
                Map<String, Object> v = completedVars(action);
                v.put("status", action + " Complete");
                assertThat(MetaMessages.followUpText(
                        new Notification(NotificationKind.ACTION_COMPLETED, "DPC", PLANT, ALERT_ID, PRESSER, v)))
                        .isEqualTo("DPC: " + action + " Complete\nPlant: UTCL-Baga\nDefect: Wheel Missing\n"
                                + "Action: " + action + " by Ravi\nTime: 13:40\nAlert ID: " + ALERT_ID);
            }
        }

        @Test
        @DisplayName("ALERT_CLOSED, DPC, Raise Alarm: old text")
        void alertClosedDpcRaiseAlarm() {
            Map<String, Object> v = completedVars("Raise Alarm");
            v.put("status", "Alert Closed");
            assertThat(MetaMessages.followUpText(
                    new Notification(NotificationKind.ALERT_CLOSED, "DPC", PLANT, ALERT_ID, PRESSER, v)))
                    .isEqualTo("DPC: Alert Closed\nPlant: UTCL-Baga\nDefect: Wheel Missing\n"
                            + "Action: Raise Alarm by Ravi\nTime: 13:40\nAlert ID: " + ALERT_ID);
        }

        private Map<String, Object> completedVars(String action) {
            Map<String, Object> v = new HashMap<>();
            v.put("action", action);
            v.put("plant", PLANT);
            v.put("defectType", "Wheel Missing");
            v.put("time", "13:40");
            v.put("alert_id", ALERT_ID);
            v.put("status", "Raise Alarm Complete");
            v.put("actionSender", Map.of("name", "Ravi", "empId", PRESSER));
            return v;
        }

        @Test
        @DisplayName("SKIP_CONFIRMED, DPC: exact Zotoc text, two spaces before 'By'")
        void skipConfirmedDpc() {
            Map<String, Object> v = new HashMap<>();
            v.put("time", "09 Dec 1:30 PM");
            v.put("returnTime", "12 Dec 1:30 PM");
            v.put("actionSender", Map.of("name", "Ravi", "empId", PRESSER));
            assertThat(MetaMessages.followUpText(
                    new Notification(NotificationKind.SKIP_CONFIRMED, "DPC", PLANT, ALERT_ID, PRESSER, v)))
                    .isEqualTo("*Alarm Skip Action Performed  By Ravi*\n09 Dec 1:30 PM\nReturns - if still seen");
        }
    }

    // ------------------------------------------------------------ conveyor unchanged

    @Nested
    @DisplayName("Conveyor unchanged")
    class Conveyor {

        @Test
        @DisplayName("conveyor_defect_alert: title first, 8 params, old order")
        void conveyorTemplate() {
            Map<String, Object> v = new HashMap<>();
            v.put("assetId", "C-17");
            v.put("plant", "UTCL-Dhar");
            v.put("defectType", "Tear");
            v.put("defectSize", "12 mm");
            v.put("defectSide", "Top");
            v.put("defectAlertReason", "Size above limit");
            v.put("time", "2026-12-09 13:27:00");
            assertThat(MetaMessages.templateBodyParameters(
                    new Notification(NotificationKind.NEW_ALERT, "CONVEYOR", "UTCL-Dhar", ALERT_ID, null, v)))
                    .containsExactly("New defect", "UTCL-Dhar", "C-17", "Tear", "12 mm", "Top",
                            "Size above limit", "2026-12-09 13:27:00");
        }

        @Test
        @DisplayName("Conveyor SKIP_CONFIRMED keeps the old text")
        void conveyorSkipText() {
            Map<String, Object> v = new HashMap<>();
            v.put("time", "09 Dec 1:30 PM");
            v.put("returnTime", "12 Dec 1:30 PM");
            v.put("actionSender", Map.of("name", "Ravi"));
            assertThat(MetaMessages.followUpText(
                    new Notification(NotificationKind.SKIP_CONFIRMED, "CONVEYOR", "UTCL-Dhar", ALERT_ID, PRESSER, v)))
                    .isEqualTo("Skip recorded by Ravi at 09 Dec 1:30 PM.\n"
                            + "This defect will alert again after 12 Dec 1:30 PM if it is still detected.");
        }

        @Test
        @DisplayName("Conveyor ACTION_COMPLETED keeps the old text")
        void conveyorActionCompletedText() {
            Map<String, Object> v = new HashMap<>();
            v.put("action", "Raise Alarm");
            v.put("plant", "UTCL-Dhar");
            v.put("defectType", "Tear");
            v.put("time", "13:40");
            v.put("alert_id", ALERT_ID);
            v.put("status", "Raise Alarm Complete");
            v.put("actionSender", Map.of("name", "Ravi"));
            assertThat(MetaMessages.followUpText(
                    new Notification(NotificationKind.ACTION_COMPLETED, "CONVEYOR", "UTCL-Dhar", ALERT_ID, PRESSER, v)))
                    .isEqualTo("CONVEYOR: Raise Alarm Complete\nPlant: UTCL-Dhar\nDefect: Tear\n"
                            + "Action: Raise Alarm by Ravi\nTime: 13:40\nAlert ID: " + ALERT_ID);
        }
    }

    // ------------------------------------------------------------ sender: ACTION_ACK on the wire

    @Nested
    @DisplayName("Sender: ACTION_ACK")
    class SenderAck {

        private MetaWhatsAppSender newSender(RestClient.Builder builder) {
            WhatsAppProperties props = new WhatsAppProperties();
            props.setGraphVersion("v23.0");
            props.setPhoneNumberId("111222333444555");
            props.setToken("t");
            return new MetaWhatsAppSender(props, builder.build(), new ObjectMapper());
        }

        @Test
        @DisplayName("Plain text to toPhone only, no template, no recipient list needed")
        void ackIsPlainTextToPresser() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MetaWhatsAppSender sender = newSender(builder);

            server.expect(once(), requestTo("https://graph.facebook.com/v23.0/111222333444555/messages"))
                    .andExpect(jsonPath("$.to").value(PRESSER))
                    .andExpect(jsonPath("$.type").value("text"))
                    .andExpect(jsonPath("$.template").doesNotExist())
                    .andExpect(jsonPath("$.text.body").value(
                            "*Alarm marked false by Ravi*\n13:30\nSent to the Insightzz Vision Team for Review"))
                    .andRespond(withSuccess("{\"messages\":[{\"id\":\"wamid.ACK\"}]}", MediaType.APPLICATION_JSON));

            SendResult r = sender.send(ack("False Defect", "Ravi", "13:30"));
            server.verify();
            assertThat(r.ok()).isTrue();
            assertThat(r.messageIds()).containsExactly("wamid.ACK");
        }

        @Test
        @DisplayName("Unsupported action or no toPhone: ok=false, no request")
        void ackRejected() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            MetaWhatsAppSender sender = newSender(builder);
            server.expect(never(), anything());

            SendResult skip = sender.send(ack("Skip Defect", "Ravi", "13:30"));
            Map<String, Object> v = new HashMap<>();
            v.put("action", "Raise Alarm");
            SendResult noPhone = sender.send(
                    new Notification(NotificationKind.ACTION_ACK, "DPC", PLANT, ALERT_ID, null, v));

            server.verify();
            assertThat(skip.ok()).isFalse();
            assertThat(skip.error()).contains("ACTION_ACK", "Skip Defect");
            assertThat(noPhone.ok()).isFalse();
            assertThat(noPhone.error()).contains("toPhone missing");
        }

        @Test
        @DisplayName("ACTION_ACK is not an alert kind (no template)")
        void notAnAlert() {
            assertThat(NotificationKind.ACTION_ACK.isAlert()).isFalse();
        }
    }
}
