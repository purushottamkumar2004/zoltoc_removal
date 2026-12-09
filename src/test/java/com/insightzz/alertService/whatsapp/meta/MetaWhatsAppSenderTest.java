package com.insightzz.alertService.whatsapp.meta;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.api.SendResult;
import com.insightzz.alertService.whatsapp.config.WhatsAppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Meta sender against a mocked HTTP server: no real Meta call. */
class MetaWhatsAppSenderTest {

    private static final String URL = "https://graph.facebook.com/v23.0/111222333444555/messages";
    private static final String TOKEN = "test-token-abc";
    private static final String ALERT_ID = "0b6c1f5e-1111-2222-3333-444455556666";
    private static final String IMAGE = "https://img.example.com/defect/42.jpg";
    private static final String PLANT = "UTCL-Baga";

    private WhatsAppProperties props;
    private MockRestServiceServer server;
    private MetaWhatsAppSender sender;

    @BeforeEach
    void setUp() {
        props = new WhatsAppProperties();
        props.setGraphVersion("v23.0");
        props.setPhoneNumberId("111222333444555");
        props.setToken(TOKEN);
        props.getTemplates().put("dpc", new LinkedHashMap<>(Map.of(
                "new-alert", "dpc_defect_alert",
                "reminder", "dpc_defect_alert",
                "re-alert-after-skip", "dpc_defect_realert")));
        props.getTemplates().put("conveyor", new LinkedHashMap<>(Map.of("new-alert", "conveyor_defect_alert")));
        props.getRecipients().put("dpc", new LinkedHashMap<>(Map.of("utcl-baga", List.of("919800000001"))));
        props.getRecipients().put("conveyor", new LinkedHashMap<>(Map.of("utcl-dhar", List.of("919800000009"))));

        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        sender = new MetaWhatsAppSender(props, builder.build(), new ObjectMapper());
    }

    // ------------------------------------------------------------ fixtures

    private static String ok(String wamid) {
        return "{\"messaging_product\":\"whatsapp\",\"contacts\":[{\"input\":\"x\",\"wa_id\":\"x\"}],"
                + "\"messages\":[{\"id\":\"" + wamid + "\"}]}";
    }

    private static Map<String, Object> dpcAlertVars() {
        Map<String, Object> v = new HashMap<>();
        v.put("assetId", 42);
        v.put("plant", PLANT);
        v.put("defectType", "Wheel Missing");
        v.put("defectSide", "Left");
        v.put("wheelNo", 7);
        v.put("time", "09 Dec 1:27 PM");
        v.put("defectImageUrl", IMAGE);
        v.put("alertId", ALERT_ID);
        v.put("PRODUCT_TYPE", "DPC");
        v.put("skipDefect", false);
        return v;
    }

    private static Notification dpc(NotificationKind kind, Map<String, Object> vars) {
        return new Notification(kind, "DPC", PLANT, ALERT_ID, null, vars);
    }

    private static Map<String, Object> sender(String name, String phone) {
        Map<String, Object> s = new HashMap<>();
        s.put("name", name);
        s.put("empId", phone);
        return s;
    }

    // ------------------------------------------------------------ alerts (templates)

    @Nested
    @DisplayName("Alert kinds: template messages")
    class Alerts {

        @Test
        @DisplayName("NEW_ALERT: URL, bearer, template, body order, image, 3 button payloads")
        void newAlertRequestMatchesContract() {
            server.expect(once(), requestTo(URL))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("Authorization", "Bearer " + TOKEN))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.messaging_product").value("whatsapp"))
                    .andExpect(jsonPath("$.to").value("919800000001"))
                    .andExpect(jsonPath("$.type").value("template"))
                    .andExpect(jsonPath("$.template.name").value("dpc_defect_alert"))
                    .andExpect(jsonPath("$.template.language.code").value("en"))
                    .andExpect(jsonPath("$.template.components", hasSize(5)))
                    // header image
                    .andExpect(jsonPath("$.template.components[0].type").value("header"))
                    .andExpect(jsonPath("$.template.components[0].parameters[0].type").value("image"))
                    .andExpect(jsonPath("$.template.components[0].parameters[0].image.link").value(IMAGE))
                    // body parameters in the fixed order
                    .andExpect(jsonPath("$.template.components[1].type").value("body"))
                    .andExpect(jsonPath("$.template.components[1].parameters[*].type",
                            contains("text", "text", "text", "text", "text", "text", "text")))
                    .andExpect(jsonPath("$.template.components[1].parameters[*].text", contains(
                            "New defect", PLANT, "42", "Wheel Missing", "Left", "7", "09 Dec 1:27 PM")))
                    // 3 quick-reply buttons
                    .andExpect(jsonPath("$.template.components[2].type").value("button"))
                    .andExpect(jsonPath("$.template.components[2].sub_type").value("quick_reply"))
                    .andExpect(jsonPath("$.template.components[2].index").value("0"))
                    .andExpect(jsonPath("$.template.components[2].parameters[0].type").value("payload"))
                    .andExpect(jsonPath("$.template.components[2].parameters[0].payload").value("DPC|RAISE|" + ALERT_ID))
                    .andExpect(jsonPath("$.template.components[3].index").value("1"))
                    .andExpect(jsonPath("$.template.components[3].parameters[0].payload").value("DPC|SKIP|" + ALERT_ID))
                    .andExpect(jsonPath("$.template.components[4].index").value("2"))
                    .andExpect(jsonPath("$.template.components[4].parameters[0].payload").value("DPC|FALSE|" + ALERT_ID))
                    .andRespond(withSuccess(ok("wamid.A1"), MediaType.APPLICATION_JSON));

            SendResult r = sender.send(dpc(NotificationKind.NEW_ALERT, dpcAlertVars()));

            server.verify();
            assertThat(r.ok()).isTrue();
            assertThat(r.error()).isNull();
            assertThat(r.messageIds()).containsExactly("wamid.A1");
        }

        @Test
        @DisplayName("One request per recipient of whatsapp.recipients.<product>.<location>")
        void oneRequestPerRecipient() {
            props.getRecipients().get("dpc").put("utcl-baga",
                    List.of("+91 98000 00001", "919800000002", "91-9800000003", "919800000002"));

            for (String[] r : new String[][]{
                    {"919800000001", "wamid.1"}, {"919800000002", "wamid.2"}, {"919800000003", "wamid.3"}}) {
                server.expect(once(), requestTo(URL))
                        .andExpect(jsonPath("$.to").value(r[0]))
                        .andExpect(jsonPath("$.template.name").value("dpc_defect_alert"))
                        .andRespond(withSuccess(ok(r[1]), MediaType.APPLICATION_JSON));
            }

            SendResult r = sender.send(dpc(NotificationKind.NEW_ALERT, dpcAlertVars()));

            server.verify();
            assertThat(r.ok()).isTrue();
            assertThat(r.messageIds()).containsExactly("wamid.1", "wamid.2", "wamid.3");
        }

        @Test
        @DisplayName("Location in the request matches config ignoring case and separators")
        void locationLookupIsLenient() {
            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.to").value("919800000001"))
                    .andRespond(withSuccess(ok("wamid.L"), MediaType.APPLICATION_JSON));

            SendResult r = sender.send(new Notification(
                    NotificationKind.NEW_ALERT, "DPC", "utcl_baga", ALERT_ID, null, dpcAlertVars()));

            server.verify();
            assertThat(r.ok()).isTrue();
        }

        @Test
        @DisplayName("REMINDER: reminder template and title, same buttons")
        void reminder() {
            Map<String, Object> v = dpcAlertVars();
            v.put("time", "09 Dec 9:27 AM");
            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.template.name").value("dpc_defect_alert"))
                    .andExpect(jsonPath("$.template.components[1].parameters[*].text", contains(
                            "Reminder, no action yet", PLANT, "42", "Wheel Missing", "Left", "7", "09 Dec 9:27 AM")))
                    .andExpect(jsonPath("$.template.components[2].parameters[0].payload").value("DPC|RAISE|" + ALERT_ID))
                    .andRespond(withSuccess(ok("wamid.R"), MediaType.APPLICATION_JSON));

            assertThat(sender.send(dpc(NotificationKind.REMINDER, v)).ok()).isTrue();
            server.verify();
        }

        @Test
        @DisplayName("RE_ALERT_AFTER_SKIP: realert template, skippedBy and skippedDate last")
        void reAlertAfterSkip() {
            Map<String, Object> v = dpcAlertVars();
            v.put("skipDefect", true);
            v.put("previousAlertId", "prev-1");
            v.put("previousAction", "Skip Defect");
            v.put("skippedBy", "Ravi");
            v.put("skippedDate", "06 Dec 10:00 AM");
            v.put("reAlertTitle", "Still detected after skip");

            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.template.name").value("dpc_defect_realert"))
                    .andExpect(jsonPath("$.template.components[1].parameters[*].text", contains(
                            PLANT, "42", "Wheel Missing", "Left", "7", "09 Dec 1:27 PM", "Ravi", "06 Dec 10:00 AM")))
                    .andExpect(jsonPath("$.template.components[4].parameters[0].payload").value("DPC|FALSE|" + ALERT_ID))
                    .andRespond(withSuccess(ok("wamid.RA"), MediaType.APPLICATION_JSON));

            assertThat(sender.send(dpc(NotificationKind.RE_ALERT_AFTER_SKIP, v)).ok()).isTrue();
            server.verify();
        }

        @Test
        @DisplayName("CONVEYOR NEW_ALERT: conveyor template, its own body order, CONVEYOR payloads")
        void conveyorNewAlert() {
            Map<String, Object> v = new HashMap<>();
            v.put("assetId", "C-17");
            v.put("plant", "UTCL-Dhar");
            v.put("defectType", "Tear");
            v.put("defectSize", "12 mm");
            v.put("defectSide", "Top");
            v.put("defectAlertReason", "Size above limit");
            v.put("time", "2026-12-09 13:27:00");
            v.put("defectImageUrl", IMAGE);
            v.put("alertId", ALERT_ID);

            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.to").value("919800000009"))
                    .andExpect(jsonPath("$.template.name").value("conveyor_defect_alert"))
                    .andExpect(jsonPath("$.template.components[1].parameters[*].text", contains(
                            "New defect", "UTCL-Dhar", "C-17", "Tear", "12 mm", "Top", "Size above limit",
                            "2026-12-09 13:27:00")))
                    .andExpect(jsonPath("$.template.components[2].parameters[0].payload").value("CONVEYOR|RAISE|" + ALERT_ID))
                    .andExpect(jsonPath("$.template.components[3].parameters[0].payload").value("CONVEYOR|SKIP|" + ALERT_ID))
                    .andExpect(jsonPath("$.template.components[4].parameters[0].payload").value("CONVEYOR|FALSE|" + ALERT_ID))
                    .andRespond(withSuccess(ok("wamid.C"), MediaType.APPLICATION_JSON));

            assertThat(sender.send(new Notification(
                    NotificationKind.NEW_ALERT, "CONVEYOR", "UTCL-Dhar", ALERT_ID, null, v)).ok()).isTrue();
            server.verify();
        }

        @Test
        @DisplayName("Missing or multi-line values become safe template text")
        void missingAndMultilineValues() {
            Map<String, Object> v = dpcAlertVars();
            v.put("defectSide", null);
            v.put("defectType", "Wheel\nMissing\t  now");
            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.template.components[1].parameters[*].text", contains(
                            "New defect", PLANT, "42", "Wheel Missing now", "-", "7", "09 Dec 1:27 PM")))
                    .andRespond(withSuccess(ok("wamid.M"), MediaType.APPLICATION_JSON));

            assertThat(sender.send(dpc(NotificationKind.NEW_ALERT, v)).ok()).isTrue();
            server.verify();
        }
    }

    // ------------------------------------------------------------ follow-ups (text)

    @Nested
    @DisplayName("Follow-up kinds: plain text to the presser")
    class FollowUps {

        private static final String PRESSER = "919811112222";

        @Test
        @DisplayName("SKIP_CONFIRMED: text to toPhone with time and return time")
        void skipConfirmed() {
            Map<String, Object> v = new HashMap<>();
            v.put("time", "09 Dec 1:30 PM");
            v.put("returnTime", "12 Dec 1:30 PM");
            v.put("actionSender", sender("Ravi", PRESSER));

            server.expect(once(), requestTo(URL))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("Authorization", "Bearer " + TOKEN))
                    .andExpect(jsonPath("$.to").value(PRESSER))
                    .andExpect(jsonPath("$.type").value("text"))
                    .andExpect(jsonPath("$.template").doesNotExist())
                    .andExpect(jsonPath("$.text.body").value(
                            "Skip recorded by Ravi at 09 Dec 1:30 PM.\n"
                                    + "This defect will alert again after 12 Dec 1:30 PM if it is still detected."))
                    .andRespond(withSuccess(ok("wamid.S"), MediaType.APPLICATION_JSON));

            SendResult r = sender.send(new Notification(
                    NotificationKind.SKIP_CONFIRMED, "DPC", PLANT, ALERT_ID, "+91 98111 12222", v));

            server.verify();
            assertThat(r.ok()).isTrue();
            assertThat(r.messageIds()).containsExactly("wamid.S");
        }

        @Test
        @DisplayName("ACTION_COMPLETED: status, plant, defect, wheel, action by, time, alert id")
        void actionCompleted() {
            Map<String, Object> v = new HashMap<>();
            v.put("action", "Raise Alarm");
            v.put("plant", PLANT);
            v.put("defectType", "Wheel Missing");
            v.put("time", "09 Dec 1:40 PM");
            v.put("wheelNo", "7");
            v.put("alert_id", ALERT_ID);
            v.put("PRODUCT_TYPE", "DPC");
            v.put("status", "Raise Alarm Complete");
            v.put("actionSender", sender("Ravi", PRESSER));

            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.to").value(PRESSER))
                    .andExpect(jsonPath("$.type").value("text"))
                    .andExpect(jsonPath("$.text.body").value(
                            "DPC: Raise Alarm Complete\nPlant: UTCL-Baga\nDefect: Wheel Missing\nWheel: 7\n"
                                    + "Action: Raise Alarm by Ravi\nTime: 09 Dec 1:40 PM\nAlert ID: " + ALERT_ID))
                    .andRespond(withSuccess(ok("wamid.AC"), MediaType.APPLICATION_JSON));

            assertThat(sender.send(new Notification(
                    NotificationKind.ACTION_COMPLETED, "DPC", PLANT, ALERT_ID, PRESSER, v)).ok()).isTrue();
            server.verify();
        }

        @Test
        @DisplayName("ALERT_CLOSED: 'Alert Closed' with asset id")
        void alertClosed() {
            Map<String, Object> v = new HashMap<>();
            v.put("PRODUCT_TYPE", "DPC");
            v.put("action", "Skip Defect");
            v.put("plant", PLANT);
            v.put("assetId", "42");
            v.put("defectType", "Wheel Missing");
            v.put("time", "09/12/2026 13:40:00");
            v.put("alert_id", ALERT_ID);
            v.put("status", "Alert Closed");
            v.put("actionSender", sender("Ravi", PRESSER));

            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.to").value(PRESSER))
                    .andExpect(jsonPath("$.text.body").value(
                            "DPC: Alert Closed\nPlant: UTCL-Baga\nAsset ID: 42\nDefect: Wheel Missing\n"
                                    + "Action: Skip Defect by Ravi\nTime: 09/12/2026 13:40:00\nAlert ID: " + ALERT_ID))
                    .andRespond(withSuccess(ok("wamid.CL"), MediaType.APPLICATION_JSON));

            assertThat(sender.send(new Notification(
                    NotificationKind.ALERT_CLOSED, "DPC", PLANT, ALERT_ID, PRESSER, v)).ok()).isTrue();
            server.verify();
        }

        @Test
        @DisplayName("Follow-up without toPhone: ok=false, no request")
        void followUpWithoutPhone() {
            server.expect(never(), anything());
            SendResult r = sender.send(new Notification(
                    NotificationKind.ALERT_CLOSED, "DPC", PLANT, ALERT_ID, null, Map.of("status", "Alert Closed")));
            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).contains("toPhone missing");
        }
    }

    // ------------------------------------------------------------ errors: never throws

    @Nested
    @DisplayName("Errors come back as SendResult(ok=false), never as an exception")
    class Errors {

        @Test
        @DisplayName("400 from Meta: ok=false with Meta's code and message")
        void badRequest() {
            server.expect(once(), requestTo(URL))
                    .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON).body(
                            "{\"error\":{\"message\":\"(#132001) Template name does not exist in the translation\","
                                    + "\"type\":\"OAuthException\",\"code\":132001,"
                                    + "\"error_data\":{\"messaging_product\":\"whatsapp\",\"details\":\"template name (dpc_defect_alert) does not exist in en\"},"
                                    + "\"fbtrace_id\":\"Abc\"}}"));

            SendResult[] r = new SendResult[1];
            assertThatCode(() -> r[0] = sender.send(dpc(NotificationKind.NEW_ALERT, dpcAlertVars())))
                    .doesNotThrowAnyException();

            server.verify();
            assertThat(r[0].ok()).isFalse();
            assertThat(r[0].messageIds()).isEmpty();
            assertThat(r[0].error()).contains("HTTP 400", "132001", "Template name does not exist",
                    "does not exist in en");
        }

        @Test
        @DisplayName("500 from Meta: ok=false")
        void serverError() {
            server.expect(once(), requestTo(URL)).andRespond(withServerError());

            SendResult[] r = new SendResult[1];
            assertThatCode(() -> r[0] = sender.send(new Notification(NotificationKind.SKIP_CONFIRMED,
                    "DPC", PLANT, ALERT_ID, "919811112222", Map.of("time", "x"))))
                    .doesNotThrowAnyException();

            server.verify();
            assertThat(r[0].ok()).isFalse();
            assertThat(r[0].error()).contains("HTTP 500");
        }

        @Test
        @DisplayName("Timeout: ok=false")
        void timeout() {
            server.expect(once(), requestTo(URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));

            SendResult r = sender.send(dpc(NotificationKind.NEW_ALERT, dpcAlertVars()));

            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).contains("timeout").contains("Read timed out");
        }

        @Test
        @DisplayName("One of two recipients fails: ok=false, the accepted id is kept")
        void partialFailure() {
            props.getRecipients().get("dpc").put("utcl-baga", List.of("919800000001", "919800000002"));
            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.to").value("919800000001"))
                    .andRespond(withSuccess(ok("wamid.OK"), MediaType.APPLICATION_JSON));
            server.expect(once(), requestTo(URL))
                    .andExpect(jsonPath("$.to").value("919800000002"))
                    .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                            .body("{\"error\":{\"message\":\"Recipient not in allowed list\",\"code\":131030}}"));

            SendResult r = sender.send(dpc(NotificationKind.NEW_ALERT, dpcAlertVars()));

            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.messageIds()).containsExactly("wamid.OK");
            assertThat(r.error()).startsWith("1/2 sent").contains("919800000002", "131030");
        }

        @Test
        @DisplayName("Missing token: ok=false, no request, no exception")
        void missingToken() {
            props.setToken(null);
            server.expect(never(), anything());

            SendResult r = sender.send(dpc(NotificationKind.NEW_ALERT, dpcAlertVars()));

            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).contains("WHATSAPP_TOKEN").doesNotContain(TOKEN);
        }

        @Test
        @DisplayName("Missing graph version and phone number id: ok=false naming both keys")
        void missingConnectionConfig() {
            props.setGraphVersion(" ");
            props.setPhoneNumberId(null);
            server.expect(never(), anything());

            SendResult r = sender.send(dpc(NotificationKind.NEW_ALERT, dpcAlertVars()));

            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).contains("whatsapp.graph-version", "whatsapp.phone-number-id");
        }

        @Test
        @DisplayName("No template for the kind: ok=false naming the key")
        void missingTemplate() {
            server.expect(never(), anything());
            SendResult r = sender.send(new Notification(
                    NotificationKind.REMINDER, "CONVEYOR", "UTCL-Dhar", ALERT_ID, null, dpcAlertVars()));
            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).contains("whatsapp.templates.conveyor.reminder");
        }

        @Test
        @DisplayName("No recipients for the location: ok=false naming the key")
        void missingRecipients() {
            server.expect(never(), anything());
            SendResult r = sender.send(new Notification(
                    NotificationKind.NEW_ALERT, "DPC", "UTCL-Dalla", ALERT_ID, null, dpcAlertVars()));
            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).contains("whatsapp.recipients.dpc.utcl-dalla");
        }

        @Test
        @DisplayName("No image URL: ok=false (the template header needs it)")
        void missingImage() {
            Map<String, Object> v = dpcAlertVars();
            v.remove("defectImageUrl");
            server.expect(never(), anything());
            SendResult r = sender.send(dpc(NotificationKind.NEW_ALERT, v));
            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).contains("defectImageUrl");
        }

        @Test
        @DisplayName("Null notification: ok=false")
        void nullNotification() {
            assertThatCode(() -> assertThat(sender.send(null).ok()).isFalse()).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Success response without a message id: ok=false")
        void noMessageId() {
            server.expect(once(), requestTo(URL))
                    .andRespond(withSuccess("{\"messaging_product\":\"whatsapp\"}", MediaType.APPLICATION_JSON));
            SendResult r = sender.send(dpc(NotificationKind.NEW_ALERT, dpcAlertVars()));
            server.verify();
            assertThat(r.ok()).isFalse();
            assertThat(r.error()).contains("No message id");
        }
    }
}
