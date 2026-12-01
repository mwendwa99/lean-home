package io.github.mwendwa99.leanhome;

import java.util.Objects;

/** Assertions for the tests (plain JDK, no libraries). */
final class T {
    private T() {}

    static void eq(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("expected " + expected + ", got " + actual);
    }

    static void yes(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
    }
}
