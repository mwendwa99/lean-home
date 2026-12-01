package io.github.mwendwa99.leanhome;

final class LatestTest {
    static void testTakeEmptyIsNull() {
        T.eq(null, new Latest<String>().take());
    }

    static void testNewestWins() {
        Latest<String> l = new Latest<>();
        l.offer("a");
        l.offer("b");
        l.offer("c");
        T.eq("c", l.take());
        T.eq(null, l.take());
    }

    static void testOfferAfterTake() {
        Latest<String> l = new Latest<>();
        l.offer("a");
        l.take();
        l.offer("b");
        T.eq("b", l.take());
    }
}
