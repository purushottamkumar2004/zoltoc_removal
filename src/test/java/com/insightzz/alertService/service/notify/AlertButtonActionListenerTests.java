package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.dto.ActionResponse;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Meta button taps reach AlertService.action like Zotoc's (CONTRACTS 3.2, 6). DPC UTCL-Baga on META so the
 * Skip reply goes back through the notifier to the presser's phone.
 */
@SpringBootTest(properties = "alerts.provider.dpc.UTCL-Baga=META")
class AlertButtonActionListenerTests extends ProviderSwitchTestSupport {

    private static final String TAPPER_PHONE = "919812345678";
    private static final String TAPPER_NAME = "Meena";

    @Autowired
    ButtonActionListener listener;

    @Autowired
    AlertButtonActionListener backendListener;

    @Test
    @DisplayName("tap on a DETECTED DPC alert -> ACTION_RECEIVED, sender stored; second tap -> IGNORED")
    void firstTapStoredSecondIgnored() {
        DpcAlertEntity alert = detectedDpc("Wheel Missing");

        listener.onButtonAction(new ButtonAction(alert.getAlertId(), ButtonAction.RAISE_ALARM, TAPPER_NAME, TAPPER_PHONE));

        DpcAlertEntity after = dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo("ACTION_RECEIVED");
        assertThat(after.getIsAlertSync()).isZero();
        assertThat(after.getAction()).isEqualTo("Raise Alarm");
        assertThat(after.getActionBy()).isEqualTo(TAPPER_PHONE);          // sessionId = senderPhone
        assertThat(after.getActionSenderName()).isEqualTo(TAPPER_NAME);
        assertThat(after.getActionSenderPhone()).isEqualTo(TAPPER_PHONE); // empId = senderPhone
        assertThat(after.getActionTime()).isNotNull();

        ActionResponse second = backendListener.handle(
                new ButtonAction(alert.getAlertId(), ButtonAction.SKIP_DEFECT, "Someone Else", "919800000000"));

        assertThat(second.getStatus()).isEqualTo("IGNORED");
        DpcAlertEntity unchanged = dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow();
        assertThat(unchanged.getAction()).isEqualTo("Raise Alarm");
        assertThat(unchanged.getActionSenderPhone()).isEqualTo(TAPPER_PHONE);

        // Raise Alarm and an ignored tap send nothing
        verifyNoInteractions(alertNotifier);
        verifyNoInteractions(zoTokClient);

        // The plant now sees the action as pending (CONTRACTS 3.3)
        assertThat(alertService.pendingRaiseAlarm(com.insightzz.alertService.enums.ProductType.DPC, DPC_SITE)
                .getAlertId()).isEqualTo(alert.getAlertId());
    }

    @Test
    @DisplayName("Skip tap -> SKIP_CONFIRMED goes back to the tapper's phone through Meta")
    void skipTapRepliesToTapper() {
        DpcAlertEntity alert = detectedDpc("Wheel Missing");

        listener.onButtonAction(new ButtonAction(alert.getAlertId(), ButtonAction.SKIP_DEFECT, TAPPER_NAME, TAPPER_PHONE));

        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.SKIP_CONFIRMED);
            assertThat(n.toPhone()).isEqualTo(TAPPER_PHONE);
            assertThat(n.alertId()).isEqualTo(alert.getAlertId());
        });
        assertThat(dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getAction())
                .isEqualTo("Skip Defect");
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("unknown alertId -> logged, no exception, nothing sent")
    void unknownAlertIdIsLogged() {
        ButtonAction tap = new ButtonAction("no-such-alert", ButtonAction.RAISE_ALARM, TAPPER_NAME, TAPPER_PHONE);

        assertThatCode(() -> listener.onButtonAction(tap)).doesNotThrowAnyException();
        assertThat(backendListener.handle(tap)).isNull();
        assertThatCode(() -> listener.onButtonAction(null)).doesNotThrowAnyException();

        assertThat(notifications()).extracting(Notification::kind).isEmpty();
        verifyNoInteractions(zoTokClient);
    }
}
