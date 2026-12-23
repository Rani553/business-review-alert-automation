package com.reviewalert.alert;

/** The alert was not delivered. The message is short and never contains the bot token. */
public class AlertDeliveryException extends RuntimeException {

    public AlertDeliveryException(String message) {
        super(message);
    }
}
