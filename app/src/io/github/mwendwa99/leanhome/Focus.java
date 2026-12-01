package io.github.mwendwa99.leanhome;

/**
 * Where the remote's focus is on the home screen: the top zone (the shelf), the Recent row or the Apps grid, and how
 * the D-pad moves it. Edges don't wrap and empty zones are skipped. No Android imports: unit-tested on the computer.
 */
final class Focus {
    static final int TOP = 0, RECENT = 1, GRID = 2;
    static final int UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3;

    int zone, index;
    boolean userMoved;
    private int topCount, recentCount, gridCount;
    /** The grid tile the focus left the grid from, going up: coming back down lands on it again. */
    private int lastGrid;
    private final int columns;

    Focus(int topCount, int recentCount, int gridCount, int columns) {
        this.columns = columns;
        setCounts(topCount, recentCount, gridCount);
        home();
    }

    /**
     * New contents (an app installed, removed or hidden): keep the focus on something that exists. Until the person
     * moves it, the focus follows the starting place (the newest recent app, which a refresh can change).
     */
    void setCounts(int topCount, int recentCount, int gridCount) {
        this.topCount = topCount;
        this.recentCount = recentCount;
        this.gridCount = gridCount;
        int n = count(zone);
        if (!userMoved || n == 0) home();
        else if (index >= n) index = n - 1;
    }

    /** The starting place: the newest recent app, else the first app, else the top bar. */
    void home() {
        userMoved = false;
        if (recentCount > 0) set(RECENT, 0);
        else if (gridCount > 0) set(GRID, 0);
        else set(TOP, 0);
    }

    /** From a lower row of the grid to the first row, same column (Back on Apple TV). True if it moved. */
    boolean toTop() {
        if (zone != GRID || index < columns) return false;
        index = index % columns;
        userMoved = true;
        return true;
    }

    /** Where Down from the top zone lands: the tile of the app the shelf is about (it can move while up there). */
    void returnTo(int gridIndex) {
        lastGrid = Math.max(0, gridIndex);
    }

    /** True if the focus changed. */
    boolean move(int dir) {
        int z = zone, i = index;
        switch (zone) {
            case TOP:
                if (dir == LEFT && i > 0) i--;
                else if (dir == RIGHT && i < topCount - 1) i++;
                else if (dir == DOWN) {
                    if (recentCount > 0) { z = RECENT; i = 0; }
                    else if (gridCount > 0) { z = GRID; i = Math.min(lastGrid, gridCount - 1); }
                }
                break;
            case RECENT:
                if (dir == LEFT && i > 0) i--;
                else if (dir == RIGHT && i < recentCount - 1) i++;
                else if (dir == UP && topCount > 0) { z = TOP; i = topCount - 1; }
                // Recent tiles are 1.5 grid tiles wide.
                else if (dir == DOWN && gridCount > 0) { z = GRID; i = Math.min(i * 3 / 2, Math.min(columns, gridCount) - 1); }
                break;
            case GRID: {
                int row = i / columns, col = i % columns;
                int lastRow = (gridCount - 1) / columns;
                if (dir == LEFT && col > 0) i--;
                else if (dir == RIGHT && col < columns - 1 && i < gridCount - 1) i++;
                else if (dir == DOWN && row < lastRow) i = Math.min(i + columns, gridCount - 1);
                else if (dir == UP && row > 0) i -= columns;
                else if (dir == UP) {
                    lastGrid = i;
                    if (recentCount > 0) { z = RECENT; i = Math.min(col * 2 / 3, recentCount - 1); }
                    else if (topCount > 0) { z = TOP; i = topCount - 1; }
                }
                break;
            }
            default:
                break;
        }
        if (z == zone && i == index) return false;
        set(z, i);
        userMoved = true;
        return true;
    }

    private int count(int z) {
        return z == TOP ? topCount : z == RECENT ? recentCount : gridCount;
    }

    private void set(int z, int i) {
        zone = z;
        index = i;
    }
}
