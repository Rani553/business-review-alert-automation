package com.reviewalert.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.reviewalert.config.TelegramBotProperties;

/** One clear line at startup, so nobody has to guess whether this app polls the bot. */
@Component
public class TelegramPollingAnnouncer {

    private static final Logger log = LoggerFactory.getLogger(TelegramPollingAnnouncer.class);

    private final TelegramBotProperties properties;
    private final boolean runOnce;

    public TelegramPollingAnnouncer(TelegramBotProperties properties, @Value("${app.run-once:false}") boolean runOnce) {
        this.properties = properties;
        this.runOnce = runOnce;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void announce() {
        if (runOnce) {
            return;
        }
        if (properties.pollingEnabled()) {
            log.info("Telegram polling is ON. Only one instance may poll a bot (a second poller gets HTTP 409), "
                    + "and polling removes any webhook of the bot.");
        } else {
            log.info("Telegram polling is OFF. Set TELEGRAM_POLLING_ENABLED=true to turn it on (one instance only).");
        }
    }
}
