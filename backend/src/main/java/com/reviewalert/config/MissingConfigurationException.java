package com.reviewalert.config;

import java.util.List;

/** One or more required settings are missing. Only the names are kept, never a value. */
public class MissingConfigurationException extends RuntimeException {

    private final List<String> names;

    public MissingConfigurationException(List<String> names) {
        super("Missing required settings: " + String.join(", ", names));
        this.names = List.copyOf(names);
    }

    public List<String> getNames() {
        return names;
    }
}
