package com.reviewalert.config;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

public class InvalidConfigurationFailureAnalyzer extends AbstractFailureAnalyzer<InvalidConfigurationException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, InvalidConfigurationException cause) {
        return new FailureAnalysis(
                "The setting " + cause.getName() + " " + cause.getProblem() + ".",
                "Set a longer " + cause.getName() + " in the .env file in the repo root (see .env.example), "
                        + "then start the app again. " + SecretHint.HOW_TO_MAKE_ONE,
                cause);
    }
}
