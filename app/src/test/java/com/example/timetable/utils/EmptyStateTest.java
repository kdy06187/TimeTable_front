package com.example.timetable.utils;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EmptyStateTest {

    @Test
    public void shouldShow_beforeLoadWithEmptyList_returnsFalse() {
        assertFalse(EmptyState.shouldShow(false, Collections.emptyList()));
    }

    @Test
    public void shouldShow_beforeLoadWithNonEmptyList_returnsFalse() {
        assertFalse(EmptyState.shouldShow(false, Collections.singletonList("item")));
    }

    @Test
    public void shouldShow_afterLoadWithEmptyList_returnsTrue() {
        assertTrue(EmptyState.shouldShow(true, Collections.emptyList()));
    }

    @Test
    public void shouldShow_afterLoadWithOneItem_returnsFalse() {
        assertFalse(EmptyState.shouldShow(true, Collections.singletonList("item")));
    }

    @Test
    public void shouldShow_whenHasLoadedIsNullAndListIsEmpty_returnsFalse() {
        assertFalse(EmptyState.shouldShow(null, Collections.emptyList()));
    }

    @Test
    public void shouldShow_whenHasLoadedIsTrueAndItemsIsNull_returnsTrue() {
        assertTrue(EmptyState.shouldShow(true, null));
    }

    @Test
    public void shouldShow_whenHasLoadedIsFalseAndItemsIsNull_returnsFalse() {
        assertFalse(EmptyState.shouldShow(false, null));
    }

    @Test
    public void shouldShow_whenBothInputsAreNull_returnsFalse() {
        assertFalse(EmptyState.shouldShow(null, null));
    }
}
