package com.reviewalert.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/** Runs the polling loop on one daemon thread, from the start of the app until it stops. */
public class TelegramPollingRunner implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(TelegramPollingRunner.class);
    private static final long STOP_WAIT_MILLIS = 5000;

    private final TelegramPollingLoop loop;
    private volatile Thread thread;

    public TelegramPollingRunner(TelegramPollingLoop loop) {
        this.loop = loop;
    }

    @Override
    public synchronized void start() {
        if (thread != null) {
            return;
        }
        Thread started = new Thread(loop::run, "telegram-polling");
        started.setDaemon(true);
        thread = started;
        started.start();
    }

    @Override
    public synchronized void stop() {
        Thread running = thread;
        if (running == null) {
            return;
        }
        running.interrupt();
        try {
            running.join(STOP_WAIT_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (running.isAlive()) {
            log.warn("Telegram polling did not stop within {} ms", STOP_WAIT_MILLIS);
        }
        thread = null;
    }

    @Override
    public boolean isRunning() {
        return thread != null;
    }
}
