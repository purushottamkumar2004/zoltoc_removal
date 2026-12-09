package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.dto.CreateAlertResponse;
import com.insightzz.alertService.entity.ConveyorAlertEntity;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Conveyor UTCL-Dhar on META (key written in lower case: matching ignores case and punctuation),
 * DPC left on the default (ZOTOC).
 */
@SpringBootTest(properties = "alerts.provider.conveyor.utcl-dhar=meta")
class ProviderMetaConveyorTests extends ProviderSwitchTestSupport {

    @Test
    @DisplayName("NEW_ALERT -> AlertNotifier once, to the site list (toPhone null); Zotoc never")
    void newAlert() {
        CreateAlertResponse response = createConveyor();

        List<Notification> sent = notifications();
        assertThat(sent).hasSize(1);
        Notification n = sent.get(0);
        assertThat(n.kind()).isEqualTo(NotificationKind.NEW_ALERT);
        assertThat(n.product()).isEqualTo("CONVEYOR");
        assertThat(n.location()).isEqualTo(CONVEYOR_SITE);
        assertThat(n.alertId()).isEqualTo(response.getAlertId());
        assertThat(n.toPhone()).isNull();
        assertThat(n.variables())
                .containsEntry("alertId", response.getAlertId())
                .containsEntry("assetId", 202)
                .containsEntry("plant", CONVEYOR_SITE)
                .containsEntry("defectType", "Belt Tear")
                .containsEntry("defectSize", "12mm")
                .containsEntry("defectSide", "Right")
                .containsEntry("defectAlertReason", "Edge damage")
                .containsEntry("defectImageUrl", IMAGE)
                .containsEntry("PRODUCT_TYPE", "CONVEYOR");
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("ACK SUCCESS -> ACTION_COMPLETED then ALERT_CLOSED, each once, to the presser; Zotoc never")
    void ackFollowUps() {
        ConveyorAlertEntity alert = pressedConveyor("Raise Alarm");

        ackSuccess(alert.getAlertId());

        List<Notification> sent = notifications();
        assertThat(sent).extracting(Notification::kind)
                .containsExactly(NotificationKind.ACTION_COMPLETED, NotificationKind.ALERT_CLOSED);
        assertThat(sent).allSatisfy(n -> {
            assertThat(n.product()).isEqualTo("CONVEYOR");
            assertThat(n.location()).isEqualTo(CONVEYOR_SITE);
            assertThat(n.alertId()).isEqualTo(alert.getAlertId());
            assertThat(n.toPhone()).isEqualTo(PRESSER_PHONE);
            assertThat(n.variables())
                    .containsEntry("alert_id", alert.getAlertId())
                    .containsEntry("action", "Raise Alarm")
                    .containsEntry("actionSender", Map.of("name", PRESSER_NAME, "empId", PRESSER_PHONE));
        });
        assertThat(sent.get(0).variables()).containsEntry("status", "Action Completed");
        assertThat(sent.get(1).variables()).containsEntry("status", "Alert Closed");
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("Mixed the other way: conveyor on META, DPC on ZOTOC")
    void mixedConveyorMetaDpcZotoc() {
        createConveyor();
        CreateAlertResponse dpc = createDpc("Wheel Missing");

        assertThat(notifications()).singleElement()
                .satisfies(n -> assertThat(n.product()).isEqualTo("CONVEYOR"));
        assertThat(zotokMessages()).singleElement().satisfies(m -> {
            assertThat(m.getChannelId()).isEqualTo(DPC_CHANNEL);
            assertThat(m.getBot().getPrefilledVariables()).containsEntry("alertId", dpc.getAlertId());
        });
    }
}
