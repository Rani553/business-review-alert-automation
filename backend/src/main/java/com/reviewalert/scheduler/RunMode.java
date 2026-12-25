package com.reviewalert.scheduler;

import java.util.Arrays;

/** Reads the run-once switch from the command line, before Spring starts. */
public final class RunMode {

    private static final String RUN_ONCE = "--app.run-once=true";

    private RunMode() {
    }

    /** True only for the argument {@code --app.run-once=true}. */
    public static boolean isRunOnce(String[] args) {
        return args != null && Arrays.stream(args).anyMatch(RUN_ONCE::equalsIgnoreCase);
    }
}
