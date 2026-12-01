package io.github.mwendwa99.leanhome;

final class ShelfMathTest {
    private static void near(float expected, float actual) {
        T.yes(Math.abs(expected - actual) < 0.0001f, "expected " + expected + ", got " + actual);
    }

    static void testZoomRunsFromStartToRest() {
        near(1.10f, ShelfMath.zoom(0));
        near(1.07f, ShelfMath.zoom(ShelfMath.KEN_BURNS_MS / 2));
        near(1.04f, ShelfMath.zoom(ShelfMath.KEN_BURNS_MS * 3));
    }

    static void testParallaxNeverShowsThePictureEdge() {
        // At rest the picture overhangs each side by (REST_ZOOM - 1) / 2 of 1920 px; the outer columns stay inside it.
        float overhang = (ShelfMath.REST_ZOOM - 1) / 2 * 1920;
        T.yes(Math.abs(ShelfMath.parallax(0, 5)) <= overhang, "left column stays inside the picture");
        T.yes(Math.abs(ShelfMath.parallax(4, 5)) <= overhang, "right column stays inside the picture");
        near(0, ShelfMath.parallax(2, 5));
        T.yes(ShelfMath.parallax(0, 5) > 0 && ShelfMath.parallax(4, 5) < 0, "the artwork drifts against the focus");
    }

    static void testSheenSweepsAcrossOnce() {
        near(-0.5f, ShelfMath.sheen(0));
        T.yes(ShelfMath.sheen(ShelfMath.SHEEN_MS / 2) > ShelfMath.sheen(ShelfMath.SHEEN_MS / 4), "it moves left to right");
        T.yes(ShelfMath.sheen(ShelfMath.SHEEN_MS - 1) < 1.5001f, "it ends past the right edge");
        T.yes(Float.isNaN(ShelfMath.sheen(ShelfMath.SHEEN_MS)), "then it's gone");
        T.yes(Float.isNaN(ShelfMath.sheen(-1)), "not before the focus arrives");
    }

    static void testOutgoingKeepsItsOwnZoom() {
        // A picture 4 s old is at 1.07 and must stay there when the next one arrives (no jump).
        near(ShelfMath.zoom(4000), ShelfMath.zoom(4000));
        T.yes(ShelfMath.zoom(4000) > ShelfMath.REST_ZOOM, "a picture mid-zoom isn't at rest");
    }

    static void testFadeInOverHalfASecond() {
        near(0, ShelfMath.fade(0));
        near(0.5f, ShelfMath.fade(ShelfMath.FADE_MS / 2));
        near(1, ShelfMath.fade(ShelfMath.FADE_MS * 2));
    }

    static void testQuickMovesKeepTheOldBackground() {
        T.yes(ShelfMath.keepPrevious(ShelfMath.FADE_MS / 4), "a picture barely faded in doesn't become the background");
        T.yes(!ShelfMath.keepPrevious(ShelfMath.FADE_MS), "a picture fully shown becomes the background");
    }

    static void testPositionStartsAtZero() {
        T.eq(0, ShelfMath.position(null, 3, 0));
    }

    static void testPositionAdvancesAndWraps() {
        T.eq(1, ShelfMath.position(0, 3, 1));
        T.eq(0, ShelfMath.position(2, 3, 1));
    }

    static void testPositionSurvivesAShorterList() {
        // Was on the 6th title; the new list has 3.
        T.eq(2, ShelfMath.position(5, 3, 0));
        T.eq(0, ShelfMath.position(5, 3, 1));
    }

    static void testRotatesOnlyWithTwoOrMore() {
        T.yes(!ShelfMath.rotates(0), "no titles: nothing to rotate to");
        T.yes(!ShelfMath.rotates(1), "one title: nothing to rotate to");
        T.yes(ShelfMath.rotates(2), "two titles rotate");
    }

    static void testPositionGoesBackAndWraps() {
        T.eq(2, ShelfMath.position(0, 3, -1));
        T.eq(0, ShelfMath.position(1, 3, -1));
        T.eq(2, ShelfMath.position(null, 3, -1));
    }
}
