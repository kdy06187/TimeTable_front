package com.example.timetable.utils;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SharedFilesTest {

    @Test
    public void choose_normalStreams_keepsOrderAndReportsZeroLeftOut() {
        SharedFiles<String> result = SharedFiles.choose(
                Arrays.asList("a", "b", "c"),
                Collections.emptyList());

        assertEquals(Arrays.asList("a", "b", "c"), result.chosen());
        assertEquals(0, result.leftOut());
    }

    @Test
    public void choose_nullElementsMixedIn_skipsNullsAndFallsBackWhenStreamsAreAllNull() {
        SharedFiles<String> fromStreams = SharedFiles.choose(
                Arrays.asList(null, "a", null, "b", null),
                Collections.singletonList("clip"));

        assertEquals(Arrays.asList("a", "b"), fromStreams.chosen());
        assertEquals(0, fromStreams.leftOut());

        SharedFiles<String> fromClips = SharedFiles.choose(
                Arrays.asList(null, null),
                Arrays.asList(null, "c1", null, "c2"));

        assertEquals(Arrays.asList("c1", "c2"), fromClips.chosen());
        assertEquals(0, fromClips.leftOut());
    }

    @Test
    public void choose_duplicateAddresses_keepsFirstOnlyWithoutCountingAsLeftOut() {
        SharedFiles<String> fromStreams = SharedFiles.choose(
                Arrays.asList("a", "b", "a", "c", "b", "a"),
                Collections.emptyList());

        assertEquals(Arrays.asList("a", "b", "c"), fromStreams.chosen());
        assertEquals(0, fromStreams.leftOut());

        SharedFiles<String> fromClips = SharedFiles.choose(
                Collections.emptyList(),
                Arrays.asList("x", "y", "x"));

        assertEquals(Arrays.asList("x", "y"), fromClips.chosen());
        assertEquals(0, fromClips.leftOut());
    }

    @Test
    public void choose_usesClipsOnlyWhenStreamsAreEmpty() {
        SharedFiles<String> withStreams = SharedFiles.choose(
                Collections.singletonList("stream-1"),
                Arrays.asList("clip-1", "clip-2"));

        assertEquals(Collections.singletonList("stream-1"), withStreams.chosen());
        assertEquals(0, withStreams.leftOut());

        SharedFiles<String> withoutStreams = SharedFiles.choose(
                Collections.emptyList(),
                Arrays.asList("clip-1", "clip-2"));

        assertEquals(Arrays.asList("clip-1", "clip-2"), withoutStreams.chosen());
        assertEquals(0, withoutStreams.leftOut());
    }

    @Test
    public void choose_exactlyTwentyAddresses_keepsAllWithZeroLeftOut() {
        List<String> twenty = numbered(20);

        SharedFiles<String> result = SharedFiles.choose(twenty, Collections.emptyList());

        assertEquals(twenty, result.chosen());
        assertEquals(0, result.leftOut());
    }

    @Test
    public void choose_twentyOneAddresses_keepsFirstTwentyAndReportsOneLeftOut() {
        List<String> twentyOne = numbered(21);

        SharedFiles<String> result = SharedFiles.choose(twentyOne, Collections.emptyList());

        assertEquals(twentyOne.subList(0, 20), result.chosen());
        assertFalse(result.chosen().contains("u21"));
        assertEquals(1, result.leftOut());

        List<String> twentyThreeClips = numbered(23);
        SharedFiles<String> clipResult = SharedFiles.choose(
                Collections.emptyList(), twentyThreeClips);

        assertEquals(twentyThreeClips.subList(0, 20), clipResult.chosen());
        assertEquals(3, clipResult.leftOut());
    }

    @Test
    public void choose_countsTwentyLimitAfterRemovingDuplicatesAndNulls() {
        List<String> twentyUniqueWithExtras = new ArrayList<>(numbered(20));
        twentyUniqueWithExtras.add(0, "u1");
        twentyUniqueWithExtras.add(5, null);
        twentyUniqueWithExtras.add("u2");
        twentyUniqueWithExtras.add("u20");

        SharedFiles<String> exact = SharedFiles.choose(
                twentyUniqueWithExtras, Collections.emptyList());

        assertEquals(numbered(20), exact.chosen());
        assertEquals(0, exact.leftOut());

        List<String> twentyTwoUniqueWithDuplicates = new ArrayList<>();
        twentyTwoUniqueWithDuplicates.add("u1");
        twentyTwoUniqueWithDuplicates.add("u1");
        twentyTwoUniqueWithDuplicates.add("u2");
        twentyTwoUniqueWithDuplicates.addAll(numbered(22));

        SharedFiles<String> exceeded = SharedFiles.choose(
                twentyTwoUniqueWithDuplicates, Collections.emptyList());

        assertEquals(numbered(20), exceeded.chosen());
        assertEquals(2, exceeded.leftOut());
    }

    @Test
    public void choose_emptyOrOnlyNullInputs_returnsEmptyWithZeroLeftOut() {
        SharedFiles<String> bothEmpty = SharedFiles.choose(
                Collections.emptyList(), Collections.emptyList());

        assertTrue(bothEmpty.chosen().isEmpty());
        assertEquals(0, bothEmpty.leftOut());

        SharedFiles<String> onlyNulls = SharedFiles.choose(
                Arrays.asList(null, null),
                Collections.singletonList(null));

        assertTrue(onlyNulls.chosen().isEmpty());
        assertEquals(0, onlyNulls.leftOut());
    }

    private static List<String> numbered(int count) {
        List<String> items = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) items.add("u" + i);
        return items;
    }
}
