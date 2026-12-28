package dev.pane.ui;

/** Responsive equal-column grid for card galleries, settings, and inventory-like layouts. */
public final class UiGrid {
    private final UiRect bounds;
    private final int columns;
    private final float rowHeight;
    private final float columnGap;
    private final float rowGap;

    private UiGrid(UiRect bounds, int columns, float rowHeight, float columnGap, float rowGap) {
        this.bounds = bounds == null ? new UiRect(0, 0, 0, 0) : bounds;
        this.columns = Math.max(1, columns);
        this.rowHeight = Math.max(0, rowHeight);
        this.columnGap = Math.max(0, columnGap);
        this.rowGap = Math.max(0, rowGap);
    }

    /** Fixed column count. */
    public static UiGrid columns(UiRect bounds, int columns, float rowHeight, float gap) {
        return new UiGrid(bounds, columns, rowHeight, gap, gap);
    }

    /** Chooses as many columns as fit without making a cell narrower than {@code minimumWidth}. */
    public static UiGrid responsive(UiRect bounds, float minimumWidth, float rowHeight, float gap) {
        float available = bounds == null ? 0 : bounds.width();
        float minimum = Math.max(1, minimumWidth);
        int columns = Math.max(1, (int) Math.floor((available + Math.max(0, gap)) / (minimum + Math.max(0, gap))));
        return new UiGrid(bounds, columns, rowHeight, gap, gap);
    }

    /** A copy with separate gaps between columns and between rows. */
    public UiGrid gaps(float columns, float rows) {
        return new UiGrid(bounds, this.columns, rowHeight, columns, rows);
    }

    /** The grid's original viewport. */
    public UiRect bounds() { return bounds; }
    /** Height of each row. */
    public float rowHeight() { return rowHeight; }
    /** Space between consecutive rows. */
    public float rowGap() { return rowGap; }
    /** Number of rows including a partial final row. */
    public int rows(int itemCount) { return itemCount <= 0 ? 0 : 1 + (itemCount - 1) / columns; }
    /** Row to reveal or invalidate for an item index. */
    public int rowOf(int index) { return index < 0 ? -1 : index / columns; }

    /** Number of columns. */
    public int columns() { return columns; }

    /** Width of one cell after the column gaps. */
    public float cellWidth() {
        return Math.max(0, (bounds.width() - (columns - 1) * columnGap) / columns);
    }

    /** The cell for item {@code index}, filling rows left to right. */
    public UiRect cell(int index) {
        int safe = Math.max(0, index);
        int column = safe % columns;
        int row = safe / columns;
        float width = cellWidth();
        return new UiRect(bounds.x() + column * (width + columnGap),
            bounds.y() + row * (rowHeight + rowGap), width, rowHeight);
    }

    /** Height the grid needs for {@code itemCount} items. */
    public float contentHeight(int itemCount) {
        int rows = rows(itemCount);
        return rows == 0 ? 0 : rows * rowHeight + (rows - 1) * rowGap;
    }
}
