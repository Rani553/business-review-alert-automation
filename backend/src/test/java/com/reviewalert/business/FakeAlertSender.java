package com.reviewalert.business;

import java.util.ArrayList;
import java.util.List;

import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.alert.AlertMessage;
import com.reviewalert.alert.AlertSender;

/** A fake {@link AlertSender}. It records what it is given, and can fail on chosen sends. */
final class FakeAlertSender implements AlertSender {

    record Sent(String chatId, AlertMessage message) {
    }

    private final List<Sent> sent = new ArrayList<>();
    private int attempts;
    private int failFromAttempt = Integer.MAX_VALUE;
    private int failUntilAttempt;

    /** The n-th call (counting from 1) and every later one throws. */
    FakeAlertSender failingFromSend(int attempt) {
        this.failFromAttempt = attempt;
        return this;
    }

    /** The first {@code count} calls throw, later ones work. */
    FakeAlertSender failingFirst(int count) {
        this.failUntilAttempt = count;
        return this;
    }

    @Override
    public void send(String chatId, AlertMessage message) {
        attempts++;
        if (attempts >= failFromAttempt || attempts <= failUntilAttempt) {
            throw new AlertDeliveryException("Telegram returned HTTP 403: Forbidden: bot was blocked by the user");
        }
        sent.add(new Sent(chatId, message));
    }

    List<Sent> sent() {
        return sent;
    }

    int attempts() {
        return attempts;
    }
}
