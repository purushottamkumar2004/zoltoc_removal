package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.dto.ActionResponse;
import com.insightzz.alertService.entity.DpcAlertEntity;
import com.insightzz.alertService.whatsapp.api.ButtonAction;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.api.SendResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Meta button taps reach AlertService.action like Zotoc's (CONTRACTS 3.2, 6). DPC UTCL-Baga on META so the
 * Skip reply goes back through the notifier to the presser's phone.
 * F15: Raise Alarm and False Defect taps get ACTION_ACK back to the tapper; Skip and ignored taps do not.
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
    @DisplayName("tap on a DETECTED DPC alert -> ACTION_RECEIVED, sender stored; second tap -> IGNORED, no reply")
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

        // Only the first tap's ACTION_ACK; the ignored second tap sends nothing (F15)
        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.ACTION_ACK);
            assertThat(n.toPhone()).isEqualTo(TAPPER_PHONE);
        });
        verifyNoInteractions(zoTokClient);

        // The plant now sees the action as pending (CONTRACTS 3.3)
        assertThat(alertService.pendingRaiseAlarm(com.insightzz.alertService.enums.ProductType.DPC, DPC_SITE)
                .getAlertId()).isEqualTo(alert.getAlertId());
    }

    @ParameterizedTest
    @ValueSource(strings = {ButtonAction.RAISE_ALARM, ButtonAction.FALSE_DEFECT})
    @DisplayName("F15: Raise Alarm / False Defect tap -> one ACTION_ACK to the tapper with action, name, time")
    void raiseAndFalseTapGetActionAck(String action) {
        DpcAlertEntity alert = detectedDpc("Wheel Missing");

        LocalDateTime before = LocalDateTime.now();
        ActionResponse response = backendListener.handle(
                new ButtonAction(alert.getAlertId(), action, TAPPER_NAME, TAPPER_PHONE));
        LocalDateTime after = LocalDateTime.now();

        assertThat(response.getStatus()).isEqualTo("SUCCESS");
        assertThat(notifications()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.ACTION_ACK);
            assertThat(n.toPhone()).isEqualTo(TAPPER_PHONE);
            assertThat(n.alertId()).isEqualTo(alert.getAlertId());
            assertThat(n.product()).isEqualTo("DPC");
            assertThat(n.location()).isEqualTo(DPC_SITE);
            assertThat(n.variables()).containsOnlyKeys("action", "actionSenderName", "time");
            assertThat(n.variable("action")).isEqualTo(action);
            assertThat(n.variable("actionSenderName")).isEqualTo(TAPPER_NAME);
            // "dd MMM h:mm a", Locale.ENGLISH, like the alerts (either side of a minute boundary)
            assertThat(n.variable("time")).isIn(
                    before.format(AlertButtonActionListener.ACK_TIME),
                    after.format(AlertButtonActionListener.ACK_TIME));
            assertThat((String) n.variable("time")).matches("\\d{2} [A-Z][a-z]{2} \\d{1,2}:\\d{2} (AM|PM)");
        });
        assertThat(dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getAction())
                .isEqualTo(action);
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @DisplayName("Skip tap -> only SKIP_CONFIRMED to the tapper's phone through Meta, no ACTION_ACK")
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

    @ParameterizedTest
    @ValueSource(strings = {ButtonAction.RAISE_ALARM, ButtonAction.FALSE_DEFECT})
    @DisplayName("F15: tap on an alert already acted on -> IGNORED, nothing sent")
    void ignoredTapGetsNoReply(String action) {
        DpcAlertEntity alert = pressedDpc("Raise Alarm");

        ActionResponse response = backendListener.handle(
                new ButtonAction(alert.getAlertId(), action, TAPPER_NAME, TAPPER_PHONE));

        assertThat(response.getStatus()).isEqualTo("IGNORED");
        verifyNoInteractions(alertNotifier);
        verifyNoInteractions(zoTokClient);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("F15: ACTION_ACK send fails (ok=false) -> logged, no exception, tap still stored")
    void failedAckIsLogged(CapturedOutput output) {
        when(alertNotifier.send(any())).thenReturn(SendResult.failure("HTTP 400 test failure"));
        DpcAlertEntity alert = detectedDpc("Wheel Missing");
        ButtonAction tap = new ButtonAction(alert.getAlertId(), ButtonAction.RAISE_ALARM, TAPPER_NAME, TAPPER_PHONE);

        ActionResponse[] response = new ActionResponse[1];
        assertThatCode(() -> response[0] = backendListener.handle(tap)).doesNotThrowAnyException();

        assertThat(response[0].getStatus()).isEqualTo("SUCCESS");
        assertThat(dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("ACTION_RECEIVED");
        assertThat(notifications()).extracting(Notification::kind).containsExactly(NotificationKind.ACTION_ACK);
        assertThat(output).contains("ACTION_ACK FAILED").contains("HTTP 400 test failure");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("F15: ACTION_ACK send throws -> logged, no exception, tap still stored")
    void throwingAckIsLogged(CapturedOutput output) {
        when(alertNotifier.send(any())).thenThrow(new IllegalStateException("boom"));
        DpcAlertEntity alert = detectedDpc("Wheel Missing");
        ButtonAction tap = new ButtonAction(alert.getAlertId(), ButtonAction.FALSE_DEFECT, TAPPER_NAME, TAPPER_PHONE);

        assertThatCode(() -> listener.onButtonAction(tap)).doesNotThrowAnyException();

        assertThat(dpcAlertRepository.findByAlertId(alert.getAlertId()).orElseThrow().getStatus())
                .isEqualTo("ACTION_RECEIVED");
        assertThat(output).contains("ACTION_ACK threw").contains("boom");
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
