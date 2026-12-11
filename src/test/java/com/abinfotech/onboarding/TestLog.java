package com.abinfotech.onboarding;

/** Prints each test step so the flow is visible in the Maven output. */
public final class TestLog {

    private TestLog() {
    }

    public static void step(String message, Object... args) {
        System.out.println("[TEST] " + String.format(message, args));
    }
}
