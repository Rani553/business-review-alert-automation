package com.reviewalert.config;

public class MissingConfigurationException extends RuntimeException {

    private final String name;

    public MissingConfigurationException(String name) {
        super("Missing required setting " + name);
        this.name = name;
    }

    public String getName() {
        return name;
    }
}
