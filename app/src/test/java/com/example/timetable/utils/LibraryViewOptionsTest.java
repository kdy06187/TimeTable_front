package com.example.timetable.utils;

import com.example.timetable.library.LibraryTree.Sort;
import com.example.timetable.utils.LibraryViewOptions.Layout;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LibraryViewOptionsTest {

    @Test
    public void defaultOptions_isListLayoutAndNameSort() {
        assertEquals(Layout.LIST, LibraryViewOptions.DEFAULT.layout());
        assertFalse(LibraryViewOptions.DEFAULT.isGrid());
        assertEquals(Sort.NAME, LibraryViewOptions.DEFAULT.sort());
    }

    @Test
    public void parse_validValues_restoresMatchingLayoutAndSort() {
        LibraryViewOptions listName = LibraryViewOptions.parse("LIST", "NAME");
        assertEquals(Layout.LIST, listName.layout());
        assertFalse(listName.isGrid());
        assertEquals(Sort.NAME, listName.sort());

        LibraryViewOptions gridRecent = LibraryViewOptions.parse("GRID", "RECENT");
        assertEquals(Layout.GRID, gridRecent.layout());
        assertTrue(gridRecent.isGrid());
        assertEquals(Sort.RECENT, gridRecent.sort());

        LibraryViewOptions listSize = LibraryViewOptions.parse("LIST", "SIZE");
        assertEquals(Layout.LIST, listSize.layout());
        assertEquals(Sort.SIZE, listSize.sort());
    }

    @Test
    public void parse_nullValues_fallsBackOnlyMissingFieldToDefault() {
        LibraryViewOptions bothNull = LibraryViewOptions.parse(null, null);
        assertEquals(Layout.LIST, bothNull.layout());
        assertEquals(Sort.NAME, bothNull.sort());

        LibraryViewOptions nullLayout = LibraryViewOptions.parse(null, "SIZE");
        assertEquals(Layout.LIST, nullLayout.layout());
        assertEquals(Sort.SIZE, nullLayout.sort());

        LibraryViewOptions nullSort = LibraryViewOptions.parse("GRID", null);
        assertEquals(Layout.GRID, nullSort.layout());
        assertEquals(Sort.NAME, nullSort.sort());
    }

    @Test
    public void parse_unknownOrMalformedValues_fallsBackOnlyInvalidFieldToDefault() {
        LibraryViewOptions badLayout = LibraryViewOptions.parse("CARDS", "RECENT");
        assertEquals(Layout.LIST, badLayout.layout());
        assertEquals(Sort.RECENT, badLayout.sort());

        LibraryViewOptions badSort = LibraryViewOptions.parse("GRID", "OLDEST");
        assertEquals(Layout.GRID, badSort.layout());
        assertEquals(Sort.NAME, badSort.sort());

        LibraryViewOptions emptyStrings = LibraryViewOptions.parse("", " ");
        assertEquals(Layout.LIST, emptyStrings.layout());
        assertEquals(Sort.NAME, emptyStrings.sort());

        LibraryViewOptions wrongCase = LibraryViewOptions.parse("grid", "size");
        assertEquals(Layout.LIST, wrongCase.layout());
        assertEquals(Sort.NAME, wrongCase.sort());
    }

    @Test
    public void withOtherLayout_togglesLayoutWithoutChangingSortOrOriginal() {
        LibraryViewOptions initial = new LibraryViewOptions(Layout.LIST, Sort.RECENT);
        LibraryViewOptions grid = initial.withOtherLayout();
        LibraryViewOptions backToList = grid.withOtherLayout();

        assertEquals(Layout.LIST, initial.layout());
        assertEquals(Sort.RECENT, initial.sort());

        assertEquals(Layout.GRID, grid.layout());
        assertTrue(grid.isGrid());
        assertEquals(Sort.RECENT, grid.sort());

        assertEquals(Layout.LIST, backToList.layout());
        assertFalse(backToList.isGrid());
        assertEquals(Sort.RECENT, backToList.sort());
    }

    @Test
    public void withSort_changesSortWithoutChangingLayoutOrOriginal() {
        LibraryViewOptions initial = new LibraryViewOptions(Layout.GRID, Sort.NAME);
        LibraryViewOptions bySize = initial.withSort(Sort.SIZE);
        LibraryViewOptions byRecent = bySize.withSort(Sort.RECENT);

        assertEquals(Layout.GRID, initial.layout());
        assertEquals(Sort.NAME, initial.sort());

        assertEquals(Layout.GRID, bySize.layout());
        assertEquals(Sort.SIZE, bySize.sort());

        assertEquals(Layout.GRID, byRecent.layout());
        assertEquals(Sort.RECENT, byRecent.sort());
    }

    @Test
    public void gridColumns_calculatesColumnsForStandardLargeFontAndLandscapeWidths() {
        assertEquals(3, LibraryViewOptions.gridColumns(360, 1.0f));
        assertEquals(2, LibraryViewOptions.gridColumns(360, 2.0f));
        assertEquals(8, LibraryViewOptions.gridColumns(800, 1.0f));
        // 96dp * 3 = 288dp 경계
        assertEquals(3, LibraryViewOptions.gridColumns(288, 1.0f));
        assertEquals(2, LibraryViewOptions.gridColumns(287, 1.0f));
    }

    @Test
    public void gridColumns_veryNarrowOrNonPositiveWidth_clampsToMinimumTwo() {
        assertEquals(2, LibraryViewOptions.gridColumns(100, 1.0f));
        assertEquals(2, LibraryViewOptions.gridColumns(100, 2.0f));
        assertEquals(2, LibraryViewOptions.gridColumns(0, 1.0f));
        assertEquals(2, LibraryViewOptions.gridColumns(-120, 1.0f));
    }

    @Test
    public void mimeTypesCommon_allSame_returnsExactType() {
        assertEquals("application/pdf",
                MimeTypes.common(Collections.singletonList("application/pdf")));
        assertEquals("image/png",
                MimeTypes.common(Arrays.asList("image/png", "image/png", "image/png")));
    }

    @Test
    public void mimeTypesCommon_samePrefixOnly_returnsGroupWildcard() {
        assertEquals("image/*",
                MimeTypes.common(Arrays.asList("image/png", "image/jpeg")));
        assertEquals("application/*",
                MimeTypes.common(Arrays.asList("application/pdf", "application/zip",
                        "application/msword")));
    }

    @Test
    public void mimeTypesCommon_mixedGroups_returnsAny() {
        assertEquals("*/*",
                MimeTypes.common(Arrays.asList("image/png", "application/pdf")));
        assertEquals("*/*",
                MimeTypes.common(Arrays.asList("image/png", "image/jpeg", "text/plain")));
        assertEquals("*/*",
                MimeTypes.common(Arrays.asList("*/*", "image/png")));
    }

    @Test
    public void mimeTypesCommon_emptyOrWithoutSlash_returnsExpectedResult() {
        assertEquals("*/*", MimeTypes.common(Collections.emptyList()));
        assertEquals("*/*", MimeTypes.common(Arrays.asList("pdf", "png")));
        assertEquals("pdf", MimeTypes.common(Arrays.asList("pdf", "pdf")));
    }
}
