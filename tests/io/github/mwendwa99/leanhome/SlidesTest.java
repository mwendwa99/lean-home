package io.github.mwendwa99.leanhome;

import java.util.Random;

final class SlidesTest {
    static void testNeverTheSamePictureTwiceInARow() {
        Random r = new Random(7);
        int now = 0;
        for (int i = 0; i < 500; i++) {
            int next = Slides.next(5, now, r);
            T.yes(next != now, "picked the same picture again");
            T.yes(next >= 0 && next < 5, "out of range: " + next);
            now = next;
        }
    }

    static void testVisitsEveryPicture() {
        Random r = new Random(3);
        boolean[] seen = new boolean[6];
        int now = 0;
        for (int i = 0; i < 300; i++) {
            now = Slides.next(6, now, r);
            seen[now] = true;
        }
        for (int i = 0; i < 6; i++) T.yes(seen[i], "never showed picture " + i);
    }

    static void testOneOrNone() {
        T.eq(0, Slides.next(1, 0, new Random(1)));
        T.eq(-1, Slides.next(0, -1, new Random(1)));
    }

    static void testBrightByDayDimAtNight() {
        T.yes(Slides.brightness(12, 0) == 1, "noon");
        T.yes(Slides.brightness(21, 29) == 1, "just before the evening fade");
        T.yes(Slides.brightness(22, 0) == Slides.NIGHT, "22:00");
        T.yes(Slides.brightness(2, 30) == Slides.NIGHT, "middle of the night");
        T.yes(Slides.brightness(5, 59) == Slides.NIGHT, "just before 06:00");
        T.yes(Slides.brightness(6, 30) == 1, "06:30");
    }

    static void testEasesInsteadOfJumping() {
        float evening = Slides.brightness(21, 45), morning = Slides.brightness(6, 15);
        T.yes(evening > Slides.NIGHT && evening < 1, "21:45 is in between: " + evening);
        T.yes(morning > Slides.NIGHT && morning < 1, "06:15 is in between: " + morning);
        for (int m = 21 * 60 + 30; m < 22 * 60; m++) {
            T.yes(Slides.brightness(m / 60, m % 60) >= Slides.brightness((m + 1) / 60, (m + 1) % 60), "evening gets dimmer at " + m);
        }
    }

    static void testDriftStaysSmall() {
        Random r = new Random(11);
        boolean moved = false;
        for (int i = 0; i < 200; i++) {
            float[] p = Slides.drift(r);
            T.yes(Math.abs(p[0]) <= Slides.DRIFT && Math.abs(p[1]) <= Slides.DRIFT, "drifted too far: " + p[0] + ", " + p[1]);
            moved |= p[0] != 0 || p[1] != 0;
        }
        T.yes(moved, "never moved");
    }
}
