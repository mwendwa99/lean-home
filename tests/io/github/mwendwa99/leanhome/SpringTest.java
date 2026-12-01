package io.github.mwendwa99.leanhome;

final class SpringTest {
    static void testKickSwingsOutAndSettlesBack() {
        Spring sp = new Spring(0.35f, 0.5f, 0);
        sp.kick(40);
        float most = 0;
        for (int i = 0; i < 240; i++) {
            sp.step(1 / 60f);
            most = Math.max(most, sp.value);
        }
        T.yes(most > 1, "a kick swings the value out (got " + most + ")");
        T.yes(sp.settled(), "and it comes back to rest");
        T.yes(Math.abs(sp.value) < 0.01f, "at its target");
    }

    static void testKickWakesASettledSpring() {
        Spring sp = new Spring(0.35f, 0.5f, 0);
        T.yes(sp.settled(), "starts at rest");
        sp.kick(10);
        T.yes(sp.step(1 / 60f), "a kicked spring is moving");
    }

    static void testSnappyFocusOvershootsALittle() {
        Spring sp = new Spring(0.22f, 0.68f, 0);
        sp.target = 1;
        float most = 0;
        for (int i = 0; i < 120; i++) {
            sp.step(1 / 60f);
            most = Math.max(most, sp.value);
        }
        T.yes(most > 1.01f && most < 1.15f, "a small overshoot, like Apple TV's focus (got " + most + ")");
    }
}
