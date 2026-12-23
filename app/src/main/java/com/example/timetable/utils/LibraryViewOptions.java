package com.example.timetable.utils;

import com.example.timetable.library.LibraryTree.Sort;

/** 자료함을 어떤 모양과 순서로 보일지. 안드로이드에 기대지 않아 JVM 테스트에서 바로 부를 수 있다. */
public final class LibraryViewOptions {

    public enum Layout {
        LIST,
        /** 아이콘 보기 */
        GRID
    }

    /** 고른 보기와 정렬을 기억해 두는 곳. */
    public interface Store {
        LibraryViewOptions load();

        void save(LibraryViewOptions options);
    }

    public static final LibraryViewOptions DEFAULT =
            new LibraryViewOptions(Layout.LIST, Sort.NAME);

    private static final int MIN_CELL_WIDTH_DP = 96;
    private static final int MIN_COLUMNS = 2;

    private final Layout layout;
    private final Sort sort;

    public LibraryViewOptions(Layout layout, Sort sort) {
        this.layout = layout;
        this.sort = sort;
    }

    /** 저장된 글자를 해석한다. 없거나 모르는 값이면 그 항목만 처음 값을 쓴다. */
    public static LibraryViewOptions parse(String layoutName, String sortName) {
        return new LibraryViewOptions(
                valueOr(Layout.values(), layoutName, DEFAULT.layout),
                valueOr(Sort.values(), sortName, DEFAULT.sort));
    }

    private static <E extends Enum<E>> E valueOr(E[] values, String name, E defaultValue) {
        for (E value : values) {
            if (value.name().equals(name)) return value;
        }
        return defaultValue;
    }

    /** 아이콘 보기의 열 수. 글꼴이 크면 칸을 넓혀 열을 줄인다. */
    public static int gridColumns(int screenWidthDp, float fontScale) {
        int columns = (int) (screenWidthDp / (MIN_CELL_WIDTH_DP * fontScale));
        return Math.max(MIN_COLUMNS, columns);
    }

    public Layout layout() {
        return layout;
    }

    public boolean isGrid() {
        return layout == Layout.GRID;
    }

    public Sort sort() {
        return sort;
    }

    public LibraryViewOptions withOtherLayout() {
        return new LibraryViewOptions(isGrid() ? Layout.LIST : Layout.GRID, sort);
    }

    public LibraryViewOptions withSort(Sort newSort) {
        return new LibraryViewOptions(layout, newSort);
    }
}
