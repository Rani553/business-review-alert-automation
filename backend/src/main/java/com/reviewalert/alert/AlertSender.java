package com.reviewalert.alert;

/** Delivers one alert to one chat. The rest of the app depends only on this interface. */
public interface AlertSender {

    /**
     * @throws AlertDeliveryException when the alert was not delivered, so the caller must keep the review unalerted
     */
    void send(String chatId, AlertMessage message);
}
