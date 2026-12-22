package com.insightzz.alertService.whatsapp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.whatsapp.api.AlertNotifier;
import com.insightzz.alertService.whatsapp.api.AlertRouting;
import com.insightzz.alertService.whatsapp.api.ButtonActionListener;
import com.insightzz.alertService.whatsapp.meta.MetaWhatsAppSender;
import com.insightzz.alertService.whatsapp.webhook.WebhookEventProcessor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Makes the Meta sender available as an {@link AlertNotifier} bean. Nothing calls it until the
 * backend's provider switch (F5) does. Creating it needs no config, so the app starts with no
 * whatsapp.* key set.
 *
 * <p>Recipients and templates come from the backend's {@link AlertRouting} bean (SiteConfigService, F19a);
 * without one, from the whatsapp.* properties.
 *
 * <p>Also the webhook's event processor (F4). Its executor is private to the module on purpose: an
 * {@code Executor} bean would replace Spring Boot's default task executor for the whole app.
 * The {@link ButtonActionListener} (backend, F5) is looked up per tap, so the app starts without one.
 */
@Configuration
@EnableConfigurationProperties(WhatsAppProperties.class)
public class WhatsAppConfiguration {

    @Bean
    public AlertNotifier metaAlertNotifier(
            WhatsAppProperties properties,
            ObjectProvider<AlertRouting> routing,
            ObjectProvider<RestClient.Builder> builders,
            ObjectProvider<ObjectMapper> objectMappers) {

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeout());
        factory.setReadTimeout(properties.getReadTimeout());

        // Own builder copy: settings here never leak into the backend's RestClient.
        RestClient restClient = builders.getIfAvailable(RestClient::builder)
                .requestFactory(factory)
                .build();

        return new MetaWhatsAppSender(properties,
                routing.getIfAvailable(() -> new PropertiesAlertRouting(properties)), restClient,
                objectMappers.getIfAvailable(ObjectMapper::new));
    }

    @Bean(destroyMethod = "close")
    public WebhookEventProcessor whatsappWebhookEventProcessor(
            ObjectProvider<ButtonActionListener> listeners,
            ObjectProvider<ObjectMapper> objectMappers) {

        AtomicInteger n = new AtomicInteger();
        ThreadFactory threads = r -> {
            Thread t = new Thread(r, "whatsapp-webhook-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
        // 2 threads, 1000 queued events; when full the request thread does the work itself
        // (slower answer to Meta, but no tap is lost).
        ThreadPoolExecutor executor = new ThreadPoolExecutor(2, 2, 60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1000), threads, new ThreadPoolExecutor.CallerRunsPolicy());

        return new WebhookEventProcessor(executor, listeners::getIfUnique,
                objectMappers.getIfAvailable(ObjectMapper::new));
    }
}
