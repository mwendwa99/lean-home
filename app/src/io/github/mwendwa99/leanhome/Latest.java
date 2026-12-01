package io.github.mwendwa99.leanhome;

/**
 * Keeps only the newest request: when the remote moves faster than pictures decode, the ones in between are skipped.
 * No Android imports: unit-tested on the computer.
 */
final class Latest<T> {
    private T pending;

    synchronized void offer(T request) {
        pending = request;
    }

    /** The newest request (cleared), or null. */
    synchronized T take() {
        T t = pending;
        pending = null;
        return t;
    }
}
