package com.reviewalert.config;

/** A required setting is present but not usable. Only the name and the rule are kept, never the value. */
public class InvalidConfigurationException extends RuntimeException {

    private final String name;
    private final String problem;

    public InvalidConfigurationException(String name, String problem) {
        super(name + " " + problem);
        this.name = name;
        this.problem = problem;
    }

    public String getName() {
        return name;
    }

    public String getProblem() {
        return problem;
    }
}
