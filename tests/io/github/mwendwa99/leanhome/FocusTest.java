package io.github.mwendwa99.leanhome;

final class FocusTest {
    private static Focus at(int zone, int index, int recent, int grid) {
        Focus f = new Focus(2, recent, grid, 6);
        f.zone = zone;
        f.index = index;
        f.userMoved = true;   // placed there by the person
        return f;
    }

    private static void is(Focus f, int zone, int index) {
        T.eq(zone + ":" + index, f.zone + ":" + f.index);
    }

    static void testHomeStartsOnRecent() {
        Focus f = new Focus(2, 4, 10, 6);
        f.home();
        is(f, Focus.RECENT, 0);
    }

    static void testHomeStartsOnGridWithoutRecents() {
        Focus f = new Focus(2, 0, 10, 6);
        f.home();
        is(f, Focus.GRID, 0);
    }

    static void testRecentClampsAtEdges() {
        Focus f = at(Focus.RECENT, 0, 4, 10);
        T.yes(!f.move(Focus.LEFT), "left at the first recent doesn't move");
        f.index = 3;
        T.yes(!f.move(Focus.RIGHT), "right at the last recent doesn't move");
        is(f, Focus.RECENT, 3);
    }

    static void testRecentMovesSideways() {
        Focus f = at(Focus.RECENT, 1, 4, 10);
        T.yes(f.move(Focus.RIGHT), "moves right");
        is(f, Focus.RECENT, 2);
    }

    static void testRecentDownMapsToGridColumn() {
        Focus f = at(Focus.RECENT, 3, 6, 20);
        f.move(Focus.DOWN);
        is(f, Focus.GRID, 4);
    }

    static void testRecentDownIntoShortGrid() {
        Focus f = at(Focus.RECENT, 5, 6, 3);
        f.move(Focus.DOWN);
        is(f, Focus.GRID, 2);
    }

    static void testGridUpMapsToRecent() {
        Focus f = at(Focus.GRID, 5, 6, 20);
        f.move(Focus.UP);
        is(f, Focus.RECENT, 3);
    }

    static void testGridUpWithoutRecentsGoesToTop() {
        Focus f = at(Focus.GRID, 2, 0, 20);
        f.move(Focus.UP);
        is(f, Focus.TOP, 1);
    }

    static void testGridUpOneRow() {
        Focus f = at(Focus.GRID, 8, 6, 20);
        f.move(Focus.UP);
        is(f, Focus.GRID, 2);
    }

    static void testGridNoWrap() {
        Focus f = at(Focus.GRID, 5, 6, 20);
        T.yes(!f.move(Focus.RIGHT), "no wrap to the next row");
        f.index = 6;
        T.yes(!f.move(Focus.LEFT), "no wrap to the previous row");
        is(f, Focus.GRID, 6);
    }

    static void testGridDownIntoShortLastRow() {
        Focus f = at(Focus.GRID, 4, 6, 8);
        f.move(Focus.DOWN);
        is(f, Focus.GRID, 7);
    }

    static void testGridLastRowDownStays() {
        Focus f = at(Focus.GRID, 7, 6, 8);
        T.yes(!f.move(Focus.DOWN), "nothing below the last row");
        is(f, Focus.GRID, 7);
    }

    static void testUpFromRecentGoesToTopRight() {
        Focus f = at(Focus.RECENT, 2, 6, 20);
        f.move(Focus.UP);
        is(f, Focus.TOP, 1);
    }

    static void testTopUpDoesNothing() {
        Focus f = at(Focus.TOP, 0, 6, 20);
        T.yes(!f.move(Focus.UP), "nothing above the top bar");
    }

    static void testTopSideways() {
        Focus f = at(Focus.TOP, 0, 6, 20);
        T.yes(f.move(Focus.RIGHT), "moves right in the top bar");
        is(f, Focus.TOP, 1);
        T.yes(!f.move(Focus.RIGHT), "stops at the end of the top bar");
    }

    static void testTopDownGoesToRecent() {
        Focus f = at(Focus.TOP, 1, 6, 20);
        f.move(Focus.DOWN);
        is(f, Focus.RECENT, 0);
    }

    static void testTopDownSkipsEmptyRecent() {
        Focus f = at(Focus.TOP, 1, 0, 20);
        f.move(Focus.DOWN);
        is(f, Focus.GRID, 0);
    }

    static void testSetCountsClampsAfterUninstall() {
        Focus f = at(Focus.GRID, 7, 6, 8);
        f.setCounts(2, 6, 5);
        is(f, Focus.GRID, 4);
    }

    static void testSetCountsLeavesEmptiedZone() {
        Focus f = at(Focus.RECENT, 2, 3, 10);
        f.setCounts(2, 0, 10);
        is(f, Focus.GRID, 0);
    }

    static void testNewCountsReHomeUntilUserMoves() {
        Focus f = new Focus(2, 0, 0, 6);
        f.setCounts(2, 3, 10);
        is(f, Focus.RECENT, 0);
        f.setCounts(2, 0, 10);
        is(f, Focus.GRID, 0);
    }

    static void testNewCountsKeepFocusAfterUserMoved() {
        Focus f = new Focus(2, 3, 10, 6);
        f.move(Focus.RIGHT);
        f.setCounts(2, 4, 10);
        is(f, Focus.RECENT, 1);
        T.yes(f.userMoved, "a move by the person is remembered");
    }

    static void testHomeForgetsUserMove() {
        Focus f = new Focus(2, 3, 10, 6);
        f.move(Focus.RIGHT);
        f.home();
        T.yes(!f.userMoved, "home() starts over");
        f.setCounts(2, 3, 10);
        is(f, Focus.RECENT, 0);
    }


    static void testUpFromFirstRowEntersShelf() {
        Focus f = new Focus(1, 0, 12, 5);
        f.index = 3;
        f.userMoved = true;
        T.yes(f.move(Focus.UP), "up from row 1 enters the shelf");
        is(f, Focus.TOP, 0);
    }

    static void testDownFromShelfReturnsToTheSameTile() {
        Focus f = new Focus(1, 0, 12, 5);
        f.index = 3;
        f.userMoved = true;
        f.move(Focus.UP);
        f.move(Focus.DOWN);
        is(f, Focus.GRID, 3);
    }

    static void testShelfSidewaysDoesntMoveFocus() {
        Focus f = new Focus(1, 0, 12, 5);
        f.move(Focus.UP);
        T.yes(!f.move(Focus.LEFT) && !f.move(Focus.RIGHT), "left/right in the shelf browse titles, not focus");
        is(f, Focus.TOP, 0);
    }

    static void testHomeStartsOnTheGridNotTheShelf() {
        Focus f = new Focus(1, 0, 12, 5);
        f.home();
        is(f, Focus.GRID, 0);
    }


    static void testToTopKeepsTheColumn() {
        Focus f = new Focus(1, 0, 30, 5);
        f.index = 23;
        f.userMoved = true;
        T.yes(f.toTop(), "a lower row goes to the first row");
        is(f, Focus.GRID, 3);
    }

    static void testToTopOnTheFirstRowDoesNothing() {
        Focus f = new Focus(1, 0, 30, 5);
        f.index = 2;
        T.yes(!f.toTop(), "already on the first row");
        is(f, Focus.GRID, 2);
    }


    static void testReturnToFollowsTheApp() {
        // The shelf's app moved from tile 2 to tile 0 while the focus was in the shelf.
        Focus f = new Focus(1, 0, 12, 5);
        f.index = 2;
        f.userMoved = true;
        f.move(Focus.UP);
        f.returnTo(0);
        f.move(Focus.DOWN);
        is(f, Focus.GRID, 0);
    }
}
