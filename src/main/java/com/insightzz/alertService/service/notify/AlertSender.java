package com.insightzz.alertService.service.notify;

import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.config.site.SiteConfigService;
import com.insightzz.alertService.dto.BotRequest;
import com.insightzz.alertService.dto.ZoTokMessageRequest;
import com.insightzz.alertService.entity.BotConfigurationEntity;
import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.whatsapp.api.AlertNotifier;
import com.insightzz.alertService.whatsapp.api.Notification;
import com.insightzz.alertService.whatsapp.api.NotificationKind;
import com.insightzz.alertService.whatsapp.api.SendResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * The one place the processors send a WhatsApp message (F5, D-007, CONTRACTS 6).
 * <p>
 * Per product + location, {@link SiteConfigService} picks the provider (database, else properties; F19a):
 * <ul>
 *   <li>ZOTOC (default): the same {@link ZoTokMessageRequest} as before F5 (bot code, channel, variables,
 *       sessionId) goes to {@link ZoTokClient#sendMessage}; its exceptions propagate exactly as before.</li>
 *   <li>META: {@link AlertNotifier#send} with the same variables; the {@link SendResult} is logged.
 *       There is never an automatic fallback to Zotoc (no double messages), and a META send never throws
 *       into the caller.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertSender {

    private final SiteConfigService siteConfig;
    private final ZoTokClient zoTokClient;
    private final AlertNotifier alertNotifier;

    /**
     * @param kind      which message
     * @param product   DPC or CONVEYOR
     * @param location  the string used for the bot_configuration lookup of this send
     * @param alertId   the alert the message is about
     * @param bot       the bot_configuration row found by the caller (used by ZOTOC only; null on META, F18)
     * @param sessionId ZOTOC: the Zotoc session to reply to (null for alert kinds, as before)
     * @param toPhone   META: null for alert kinds (site recipient list), the presser's phone for follow-ups
     * @param variables the variables both providers get (CONTRACTS 5)
     */
    /**
     * F18: true when the site is on META ({@link SiteConfigService#provider}). The callers then skip the
     * bot_configuration lookup (a META site needs no row); on ZOTOC they look it up exactly as before.
     * Use the same location as the {@link #send} that follows.
     */
    public boolean usesMeta(ProductType product, String location) {
        return siteConfig.provider(product, location) == AlertProvider.META;
    }

    public void send(NotificationKind kind,
                     ProductType product,
                     String location,
                     String alertId,
                     BotConfigurationEntity bot,
                     String sessionId,
                     String toPhone,
                     Map<String, Object> variables) {

        // bot == null: usesMeta() said META a moment ago. The configuration can change between the two calls now
        // (F19a), and ZOTOC cannot send without a bot row, so the first answer stands.
        if (bot == null || siteConfig.provider(product, location) == AlertProvider.META) {
            sendViaMeta(kind, product, location, alertId, toPhone, variables);
            return;
        }

        BotRequest botRequest = BotRequest.builder()
                .code(bot.getBotCode())
                .prefilledVariables(variables)
                .build();

        ZoTokMessageRequest message = ZoTokMessageRequest.builder()
                .channelId(bot.getChannelId())
                .sessionId(sessionId)
                .bot(botRequest)
                .build();

        zoTokClient.sendMessage(message);
    }

    private void sendViaMeta(NotificationKind kind,
                             ProductType product,
                             String location,
                             String alertId,
                             String toPhone,
                             Map<String, Object> variables) {
        try {
            SendResult result = alertNotifier.send(new Notification(
                    kind, product.name(), location, alertId, toPhone, variables));

            if (result != null && result.ok()) {
                log.info("META send ok | kind={} | product={} | location={} | alertId={} | ids={}",
                        kind, product, location, alertId, result.messageIds());
            } else {
                log.error("META send FAILED (no Zotoc fallback) | kind={} | product={} | location={} | alertId={} | ids={} | error={}",
                        kind, product, location, alertId,
                        result == null ? null : result.messageIds(),
                        result == null ? "no result" : result.error());
            }
        } catch (RuntimeException ex) {
            log.error("META send threw (no Zotoc fallback) | kind={} | product={} | location={} | alertId={}",
                    kind, product, location, alertId, ex);
        }
    }
}
