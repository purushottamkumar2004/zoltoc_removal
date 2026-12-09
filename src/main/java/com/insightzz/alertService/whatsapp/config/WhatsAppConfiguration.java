package com.insightzz.alertService.whatsapp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.whatsapp.api.AlertNotifier;
import com.insightzz.alertService.whatsapp.meta.MetaWhatsAppSender;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Makes the Meta sender available as an {@link AlertNotifier} bean. Nothing calls it until the
 * backend's provider switch (F5) does. Creating it needs no config, so the app starts with no
 * whatsapp.* key set.
 */
@Configuration
@EnableConfigurationProperties(WhatsAppProperties.class)
public class WhatsAppConfiguration {

    @Bean
    public AlertNotifier metaAlertNotifier(
            WhatsAppProperties properties,
            ObjectProvider<RestClient.Builder> builders,
            ObjectProvider<ObjectMapper> objectMappers) {

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeout());
        factory.setReadTimeout(properties.getReadTimeout());

        // Own builder copy: settings here never leak into the backend's RestClient.
        RestClient restClient = builders.getIfAvailable(RestClient::builder)
                .requestFactory(factory)
                .build();

        return new MetaWhatsAppSender(properties, restClient,
                objectMappers.getIfAvailable(ObjectMapper::new));
    }
}
