package com.insightzz.alertService.whatsapp.meta;

import com.insightzz.alertService.whatsapp.api.ButtonAction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The webhook reads back exactly the payloads F3 puts on the buttons (D-005). */
class MetaMessagesButtonPayloadTest {

    @Test
    void parsesEveryPayloadF3Sends() {
        List<String> payloads = MetaMessages.buttonPayloads("dpc", "a-1");

        assertThat(payloads.stream().map(MetaMessages::parseButtonPayload).toList()).containsExactly(
                new MetaMessages.ButtonPayload("DPC", ButtonAction.RAISE_ALARM, "a-1"),
                new MetaMessages.ButtonPayload("DPC", ButtonAction.SKIP_DEFECT, "a-1"),
                new MetaMessages.ButtonPayload("DPC", ButtonAction.FALSE_DEFECT, "a-1"));
        assertThat(MetaMessages.parseButtonPayload("CONVEYOR|FALSE|x-9"))
                .isEqualTo(new MetaMessages.ButtonPayload("CONVEYOR", "False Defect", "x-9"));
    }

    @Test
    void rejectsAnythingElse() {
        for (String bad : new String[]{null, "", "Raise Alarm", "DPC|RAISE", "DPC|RAISE|", "|RAISE|a-1",
                "DPC|ESCALATE|a-1", "DPC|RAISE|a-1|b"}) {
            assertThat(MetaMessages.parseButtonPayload(bad)).as(String.valueOf(bad)).isNull();
        }
    }
}
