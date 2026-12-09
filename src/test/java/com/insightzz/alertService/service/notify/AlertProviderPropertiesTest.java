package com.insightzz.alertService.service.notify;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static com.insightzz.alertService.enums.ProductType.CONVEYOR;
import static com.insightzz.alertService.enums.ProductType.DPC;
import static org.assertj.core.api.Assertions.assertThat;

/** alerts.provider.&lt;product&gt;.&lt;location&gt; lookup, bound the way Spring binds application.properties. */
class AlertProviderPropertiesTest {

    private static AlertProviderProperties bind(Map<String, String> props) {
        return new Binder(new MapConfigurationPropertySource(props))
                .bind("alerts", AlertProviderProperties.class)
                .orElseGet(AlertProviderProperties::new);
    }

    @Test
    void missingKeyMeansZotoc() {
        AlertProviderProperties p = bind(Map.of());
        assertThat(p.providerFor(DPC, "UTCL-Baga")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(p.providerFor(CONVEYOR, "UTCL-Dhar")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(p.providerFor(null, "UTCL-Baga")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(p.providerFor(DPC, null)).isEqualTo(AlertProvider.ZOTOC);
    }

    @Test
    void perProductAndLocationIgnoringCaseAndPunctuation() {
        AlertProviderProperties p = bind(Map.of(
                "alerts.provider.dpc.utcl-baga", "META",
                "alerts.provider.CONVEYOR.UTCL_Dalla", "meta",
                "alerts.provider.conveyor.utcl-dhar", "ZOTOC"));

        assertThat(p.providerFor(DPC, "UTCL-Baga")).isEqualTo(AlertProvider.META);
        assertThat(p.providerFor(DPC, "utcl baga")).isEqualTo(AlertProvider.META);
        assertThat(p.providerFor(CONVEYOR, "UTCL-Baga")).isEqualTo(AlertProvider.ZOTOC); // other product
        assertThat(p.providerFor(CONVEYOR, "UTCL-Dalla")).isEqualTo(AlertProvider.META);
        assertThat(p.providerFor(CONVEYOR, "UTCL-Dhar")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(p.providerFor(DPC, "UTCL-Dhar")).isEqualTo(AlertProvider.ZOTOC);       // no key
    }

    @Test
    void unknownOrBlankValueMeansZotoc() {
        AlertProviderProperties p = bind(Map.of(
                "alerts.provider.dpc.utcl-baga", "WHATSAPP",
                "alerts.provider.dpc.utcl-dalla", " "));

        assertThat(p.providerFor(DPC, "UTCL-Baga")).isEqualTo(AlertProvider.ZOTOC);
        assertThat(p.providerFor(DPC, "UTCL-Dalla")).isEqualTo(AlertProvider.ZOTOC);
    }
}
