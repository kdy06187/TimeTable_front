package com.example.timetable.viewmodel;

import com.example.timetable.lms.LmsModels;
import com.example.timetable.lms.LmsModels.CourseNotice;
import com.example.timetable.lms.LmsModels.Notice;
import com.example.timetable.lms.LmsModels.NoticeCourse;
import com.example.timetable.lms.LmsModels.NoticeData;
import com.example.timetable.lms.LmsModels.NoticeSection;
import com.example.timetable.lms.LmsModels.Term;
import com.example.timetable.lms.LmsRepository.Status;
import com.example.timetable.lms.LmsTime;
import com.example.timetable.lms.NoticeRules;
import com.example.timetable.utils.NoticeText;
import com.example.timetable.viewmodel.NoticeLine.Type;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NoticeSectionTest {

    @Test
    public void sections_ordersCoursesByNewestNoticeAndSortsNewestFirstInsideSection()
            throws Exception {
        long t1 = parse("2026-12-10T00:00:00Z");
        long t2 = parse("2026-12-15T00:00:00Z");
        long t3 = parse("2026-12-18T00:00:00Z");
        long t4 = parse("2026-12-20T12:00:00Z");
        long t5 = parse("2026-12-21T10:00:00Z");
        long t6 = parse("2026-12-22T00:00:00Z");

        List<CourseNotice> input = Arrays.asList(
                courseNotice(20L, "알고리즘", notice(201L, t2)),
                courseNotice(10L, "자료구조", notice(101L, t3)),
                courseNotice(30L, "운영체제", notice(301L, t1)),
                courseNotice(10L, "자료구조", notice(102L, t5)),
                courseNotice(20L, "알고리즘", notice(202L, t4)),
                courseNotice(30L, "운영체제", notice(302L, t6))
        );

        List<NoticeSection> sections = NoticeRules.sections(input);

        assertEquals(Arrays.asList(30L, 10L, 20L), sectionCourseIds(sections));
        assertEquals(Arrays.asList(302L, 301L), noticeIds(sections.get(0)));
        assertEquals(Arrays.asList(102L, 101L), noticeIds(sections.get(1)));
        assertEquals(Arrays.asList(202L, 201L), noticeIds(sections.get(2)));
    }

    @Test
    public void sections_placesNullPostedAtLastInsideSectionAndAfterDatedCourses()
            throws Exception {
        long older = parse("2026-12-19T00:00:00Z");
        long newer = parse("2026-12-20T00:00:00Z");

        List<CourseNotice> input = Arrays.asList(
                courseNotice(20L, "알고리즘", notice(201L, null)),
                courseNotice(10L, "자료구조", notice(999L, null)),
                courseNotice(40L, "네트워크", notice(401L, older)),
                courseNotice(30L, "운영체제", notice(301L, null)),
                courseNotice(10L, "자료구조", notice(101L, newer)),
                courseNotice(20L, "알고리즘", notice(205L, null))
        );

        List<NoticeSection> sections = NoticeRules.sections(input);

        assertEquals(Arrays.asList(10L, 40L, 30L, 20L), sectionCourseIds(sections));
        assertEquals(Arrays.asList(101L, 999L), noticeIds(sections.get(0)));
        assertEquals(Collections.singletonList(401L), noticeIds(sections.get(1)));
        assertEquals(Collections.singletonList(301L), noticeIds(sections.get(2)));
        assertEquals(Arrays.asList(205L, 201L), noticeIds(sections.get(3)));
    }

    @Test
    public void sections_breaksSamePostedAtTieByHigherNoticeIdFirst() throws Exception {
        long sameTime = parse("2026-12-21T13:10:00Z");

        List<CourseNotice> input = Arrays.asList(
                courseNotice(10L, "자료구조", notice(101L, sameTime)),
                courseNotice(30L, "운영체제", notice(103L, sameTime)),
                courseNotice(20L, "알고리즘", notice(200L, sameTime)),
                courseNotice(10L, "자료구조", notice(105L, sameTime))
        );

        List<NoticeSection> sections = NoticeRules.sections(input);

        assertEquals(Arrays.asList(20L, 10L, 30L), sectionCourseIds(sections));
        assertEquals(Collections.singletonList(200L), noticeIds(sections.get(0)));
        assertEquals(Arrays.asList(105L, 101L), noticeIds(sections.get(1)));
        assertEquals(Collections.singletonList(103L), noticeIds(sections.get(2)));
    }

    @Test
    public void sameNamedCourses_groupSeparatelyByCourseIdAndCollapseIndependently()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        NoticeData data = new NoticeData(now, Arrays.asList(
                course(20L, "세미나", current, now,
                        notice(201L, parse("2026-12-21T00:00:00Z"))),
                course(10L, "세미나", current, now,
                        notice(101L, parse("2026-12-20T00:00:00Z")),
                        notice(102L, parse("2026-12-22T00:00:00Z")))
        ));
        NoticeScreen screen = NoticeScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, now);

        assertEquals(2, screen.sections().size());
        assertEquals(Arrays.asList(10L, 20L), sectionCourseIds(screen.sections()));
        assertEquals("세미나", screen.sections().get(0).courseName());
        assertEquals("세미나", screen.sections().get(1).courseName());
        assertEquals(Arrays.asList(102L, 101L), noticeIds(screen.sections().get(0)));
        assertEquals(Collections.singletonList(201L), noticeIds(screen.sections().get(1)));

        List<NoticeLine> firstCollapsed = NoticeLine.of(screen, Collections.singleton(10L));
        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(firstCollapsed));
        assertEquals(10L, firstCollapsed.get(0).section().courseId());
        assertTrue(firstCollapsed.get(0).collapsed());
        assertEquals(20L, firstCollapsed.get(1).section().courseId());
        assertFalse(firstCollapsed.get(1).collapsed());
        assertEquals(Collections.singletonList(201L), noticeIds(firstCollapsed));

        List<NoticeLine> secondCollapsed = NoticeLine.of(screen, Collections.singleton(20L));
        assertEquals(Arrays.asList(
                Type.SECTION, Type.NOTICE, Type.NOTICE, Type.SECTION, Type.RECEIVED),
                lineTypes(secondCollapsed));
        assertEquals(10L, secondCollapsed.get(0).section().courseId());
        assertFalse(secondCollapsed.get(0).collapsed());
        assertEquals(20L, secondCollapsed.get(3).section().courseId());
        assertTrue(secondCollapsed.get(3).collapsed());
        assertEquals(Arrays.asList(102L, 101L), noticeIds(secondCollapsed));
    }

    @Test
    public void coursesWithoutNotices_haveNoSection() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        NoticeData data = new NoticeData(now, Arrays.asList(
                course(10L, "자료구조", current, now),
                course(20L, "알고리즘", current, now, notice(201L, now)),
                course(30L, "운영체제", current, LmsModels.NEVER)
        ));
        NoticeScreen screen = NoticeScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, now);

        assertEquals(Collections.singletonList(20L), sectionCourseIds(screen.sections()));
        assertEquals("알고리즘", screen.sections().get(0).courseName());
    }

    @Test
    public void rows_followsSectionOrder() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        // 자료구조의 오래된 공지(102)가 알고리즘의 공지(201)보다 이전이어도 섹션 순서대로 뒤에 온다.
        NoticeData data = new NoticeData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        notice(102L, parse("2026-12-10T00:00:00Z")),
                        notice(101L, parse("2026-12-22T00:00:00Z"))),
                course(20L, "알고리즘", current, now,
                        notice(201L, parse("2026-12-21T00:00:00Z")))
        ));
        NoticeScreen screen = NoticeScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, now);

        assertEquals(Arrays.asList(10L, 20L), sectionCourseIds(screen.sections()));
        List<Long> rowIds = new ArrayList<>();
        for (CourseNotice item : screen.rows()) {
            rowIds.add(item.notice().id());
        }
        assertEquals(Arrays.asList(101L, 102L, 201L), rowIds);
    }

    @Test
    public void collapsingOneCourse_hidesOnlyItsNoticesAndKeepsHeaderAndCount() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        NoticeData data = new NoticeData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        notice(101L, parse("2026-12-22T00:00:00Z")),
                        notice(102L, parse("2026-12-20T00:00:00Z"))),
                course(20L, "알고리즘", current, now,
                        notice(201L, parse("2026-12-21T00:00:00Z")))
        ));
        NoticeScreen screen = NoticeScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, now);

        List<NoticeLine> lines = NoticeLine.of(screen, Collections.singleton(10L));

        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(lines));

        NoticeLine collapsedHeader = lines.get(0);
        assertTrue(collapsedHeader.collapsed());
        assertEquals(10L, collapsedHeader.section().courseId());
        assertEquals("자료구조", collapsedHeader.section().courseName());
        assertEquals(2, collapsedHeader.section().notices().size());
        assertEquals("2개", NoticeText.sectionCount(collapsedHeader.section()));

        NoticeLine expandedHeader = lines.get(1);
        assertFalse(expandedHeader.collapsed());
        assertEquals(20L, expandedHeader.section().courseId());
        assertEquals("알고리즘", expandedHeader.section().courseName());
        assertEquals("1개", NoticeText.sectionCount(expandedHeader.section()));

        assertFalse(lines.get(2).collapsed());
        assertFalse(lines.get(3).collapsed());
        assertEquals(Collections.singletonList(201L), noticeIds(lines));
    }

    @Test
    public void collapsingAllCourses_keepsMessageHeadersAndReceivedWithoutEmptyMessage()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        NoticeData data = new NoticeData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        notice(101L, parse("2026-12-22T00:00:00Z")),
                        notice(102L, parse("2026-12-20T00:00:00Z"))),
                course(20L, "알고리즘", current, now,
                        notice(201L, parse("2026-12-21T00:00:00Z")))
        ));
        NoticesState state = loadedState(data, Collections.singletonList("운영체제"));
        NoticeScreen screen = NoticeScreen.of(Status.CONNECTED, state, false, now);

        List<NoticeLine> lines = NoticeLine.of(screen, setOf(10L, 20L));

        assertNull(screen.emptyMessage());
        assertEquals(Arrays.asList(Type.MESSAGE, Type.SECTION, Type.SECTION, Type.RECEIVED),
                lineTypes(lines));

        assertEquals("1개 과목을 불러오지 못했습니다: 운영체제", lines.get(0).text());
        assertFalse(lines.get(0).collapsed());

        assertEquals(10L, lines.get(1).section().courseId());
        assertTrue(lines.get(1).collapsed());
        assertEquals("2개", NoticeText.sectionCount(lines.get(1).section()));

        assertEquals(20L, lines.get(2).section().courseId());
        assertTrue(lines.get(2).collapsed());
        assertEquals("1개", NoticeText.sectionCount(lines.get(2).section()));

        assertNotNull(screen.receivedText());
        assertEquals(screen.receivedText(), lines.get(3).text());
        assertFalse(lines.get(3).collapsed());
        assertFalse(lineTypes(lines).contains(Type.EMPTY));
        assertFalse(lineTypes(lines).contains(Type.NOTICE));
    }

    @Test
    public void unknownCourseIdInCollapsedSet_doesNotAffectVisibleSections() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        NoticeData data = new NoticeData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        notice(101L, parse("2026-12-22T00:00:00Z"))),
                course(20L, "알고리즘", current, now,
                        notice(201L, parse("2026-12-21T00:00:00Z")))
        ));
        NoticeScreen screen = NoticeScreen.of(
                Status.CONNECTED, loadedState(data, Collections.emptyList()), false, now);

        List<NoticeLine> baseline = NoticeLine.of(screen, Collections.emptySet());
        List<NoticeLine> withUnknownOnly = NoticeLine.of(screen, setOf(999L, 888L));
        assertEquals(lineTypes(baseline), lineTypes(withUnknownOnly));
        assertEquals(noticeIds(baseline), noticeIds(withUnknownOnly));
        for (NoticeLine line : withUnknownOnly) {
            assertFalse(line.collapsed());
        }

        List<NoticeLine> withKnownAndUnknown = NoticeLine.of(screen, setOf(10L, 999L));
        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(withKnownAndUnknown));
        assertTrue(withKnownAndUnknown.get(0).collapsed());
        assertEquals(10L, withKnownAndUnknown.get(0).section().courseId());
        assertFalse(withKnownAndUnknown.get(1).collapsed());
        assertEquals(20L, withKnownAndUnknown.get(1).section().courseId());
        assertEquals(Collections.singletonList(201L), noticeIds(withKnownAndUnknown));
    }

    @Test
    public void collapsedCourseWithNewNotice_staysCollapsedAndUpdatesCount() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        Set<Long> collapsed = Collections.singleton(10L);

        NoticeData beforeData = new NoticeData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        notice(101L, parse("2026-12-22T00:00:00Z"))),
                course(20L, "알고리즘", current, now,
                        notice(201L, parse("2026-12-21T00:00:00Z")))
        ));
        NoticeScreen beforeScreen = NoticeScreen.of(
                Status.CONNECTED, loadedState(beforeData, Collections.emptyList()), false, now);
        List<NoticeLine> beforeLines = NoticeLine.of(beforeScreen, collapsed);
        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(beforeLines));
        assertTrue(beforeLines.get(0).collapsed());
        assertEquals("1개", NoticeText.sectionCount(beforeLines.get(0).section()));

        NoticeData afterData = new NoticeData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        notice(102L, parse("2026-12-22T00:25:00Z")),
                        notice(101L, parse("2026-12-22T00:00:00Z"))),
                course(20L, "알고리즘", current, now,
                        notice(201L, parse("2026-12-21T00:00:00Z")))
        ));
        NoticeScreen afterScreen = NoticeScreen.of(
                Status.CONNECTED, loadedState(afterData, Collections.emptyList()), false, now);
        List<NoticeLine> afterLines = NoticeLine.of(afterScreen, collapsed);

        assertEquals(Arrays.asList(Type.SECTION, Type.SECTION, Type.NOTICE, Type.RECEIVED),
                lineTypes(afterLines));
        assertTrue(afterLines.get(0).collapsed());
        assertEquals(10L, afterLines.get(0).section().courseId());
        assertEquals(2, afterLines.get(0).section().notices().size());
        assertEquals("2개", NoticeText.sectionCount(afterLines.get(0).section()));
        assertEquals("자료구조, 공지 2개", NoticeText.spokenSection(afterLines.get(0).section()));
        assertEquals(Collections.singletonList(201L), noticeIds(afterLines));
    }

    @Test
    public void notConnectedAndEmptyList_returnEmptySectionsAndExpectedLines() throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        assertTrue(NoticeRules.sections(Collections.emptyList()).isEmpty());

        NoticeScreen notConnected = NoticeScreen.of(
                Status.NOT_CONNECTED, NoticesState.EMPTY, false, now);
        assertTrue(notConnected.sections().isEmpty());
        assertTrue(notConnected.rows().isEmpty());
        assertTrue(NoticeLine.of(notConnected, Collections.singleton(10L)).isEmpty());

        NoticeData zeroCourses = new NoticeData(now, Collections.emptyList());
        NoticeScreen zeroCoursesScreen = NoticeScreen.of(
                Status.CONNECTED, loadedState(zeroCourses, Collections.emptyList()), false, now);
        assertTrue(zeroCoursesScreen.sections().isEmpty());
        List<NoticeLine> zeroCourseLines = NoticeLine.of(
                zeroCoursesScreen, Collections.singleton(10L));
        assertEquals(Arrays.asList(Type.EMPTY, Type.RECEIVED), lineTypes(zeroCourseLines));
        assertEquals("활성 과목이 없습니다", zeroCourseLines.get(0).text());

        NoticeData zeroNotices = new NoticeData(now, Collections.singletonList(
                course(10L, "자료구조", currentTerm(), now)));
        NoticeScreen zeroNoticesScreen = NoticeScreen.of(
                Status.CONNECTED, loadedState(zeroNotices, Collections.emptyList()), false, now);
        assertTrue(zeroNoticesScreen.sections().isEmpty());
        List<NoticeLine> zeroNoticeLines = NoticeLine.of(
                zeroNoticesScreen, Collections.singleton(10L));
        assertEquals(Arrays.asList(Type.EMPTY, Type.RECEIVED), lineTypes(zeroNoticeLines));
        assertEquals("공지가 없습니다", zeroNoticeLines.get(0).text());
    }

    @Test
    public void noticeText_formatsSectionCountAndSpokenSection() throws Exception {
        long t = parse("2026-12-21T13:10:00Z");
        NoticeSection threeNotices = new NoticeSection(10L, "자료구조", Arrays.asList(
                courseNotice(10L, "자료구조", notice(1L, t)),
                courseNotice(10L, "자료구조", notice(2L, t)),
                courseNotice(10L, "자료구조", notice(3L, t))
        ));
        assertEquals("3개", NoticeText.sectionCount(threeNotices));
        assertEquals("자료구조, 공지 3개", NoticeText.spokenSection(threeNotices));

        NoticeSection oneNotice = new NoticeSection(20L, "창의설계", Collections.singletonList(
                courseNotice(20L, "창의설계", notice(4L, t))
        ));
        assertEquals("1개", NoticeText.sectionCount(oneNotice));
        assertEquals("창의설계, 공지 1개", NoticeText.spokenSection(oneNotice));
    }

    @Test
    public void isSameLine_matchesSameScreenLinesAcrossCollapseChangesAndDistinguishesOthers()
            throws Exception {
        long now = parse("2026-12-22T00:30:00Z");
        Term current = currentTerm();
        NoticeData data = new NoticeData(now, Arrays.asList(
                course(10L, "자료구조", current, now,
                        notice(101L, parse("2026-12-22T00:00:00Z")),
                        notice(102L, parse("2026-12-20T00:00:00Z"))),
                course(20L, "알고리즘", current, now,
                        notice(201L, parse("2026-12-21T00:00:00Z")))
        ));
        NoticeScreen screen = NoticeScreen.of(
                Status.CONNECTED,
                loadedState(data, Collections.singletonList("운영체제")),
                false, now);

        List<NoticeLine> expanded = NoticeLine.of(screen, Collections.emptySet());
        List<NoticeLine> collapsed = NoticeLine.of(screen, Collections.singleton(10L));

        assertTrue(expanded.get(0).isSameLine(collapsed.get(0)));
        assertTrue(expanded.get(1).isSameLine(collapsed.get(1)));
        assertTrue(expanded.get(4).isSameLine(collapsed.get(2)));
        assertTrue(expanded.get(5).isSameLine(collapsed.get(3)));
        assertTrue(expanded.get(6).isSameLine(collapsed.get(4)));

        assertFalse(expanded.get(1).isSameLine(expanded.get(4)));
        assertFalse(expanded.get(2).isSameLine(expanded.get(3)));
        assertFalse(expanded.get(1).isSameLine(expanded.get(2)));
        assertFalse(expanded.get(0).isSameLine(expanded.get(6)));
    }

    private static NoticesState loadedState(NoticeData data, List<String> failed) {
        return new NoticesState(true, data, false, null, failed);
    }

    private static Term currentTerm() throws Exception {
        return new Term(2L, "현재 학기",
                parse("2026-09-01T00:00:00Z"), parse("2026-12-28T00:00:00Z"));
    }

    private static NoticeCourse course(long id, String name, Term term, long fetchedAt,
                                       Notice... notices) {
        return new NoticeCourse(id, name, term, fetchedAt, Arrays.asList(notices));
    }

    private static Notice notice(long id, Long postedAt) {
        return new Notice(id, "공지 " + id, postedAt, "", false, null);
    }

    private static CourseNotice courseNotice(long courseId, String courseName, Notice notice) {
        return new CourseNotice(courseId, courseName, notice);
    }

    private static Set<Long> setOf(Long... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }

    private static List<Long> sectionCourseIds(List<NoticeSection> sections) {
        List<Long> ids = new ArrayList<>();
        for (NoticeSection section : sections) {
            ids.add(section.courseId());
        }
        return ids;
    }

    private static List<Long> noticeIds(NoticeSection section) {
        List<Long> ids = new ArrayList<>();
        for (CourseNotice item : section.notices()) {
            ids.add(item.notice().id());
        }
        return ids;
    }

    private static List<Long> noticeIds(List<NoticeLine> lines) {
        List<Long> ids = new ArrayList<>();
        for (NoticeLine line : lines) {
            if (line.type() == Type.NOTICE) {
                ids.add(line.notice().notice().id());
            }
        }
        return ids;
    }

    private static List<Type> lineTypes(List<NoticeLine> lines) {
        List<Type> types = new ArrayList<>();
        for (NoticeLine line : lines) {
            types.add(line.type());
        }
        return types;
    }

    private static long parse(String text) throws Exception {
        return LmsTime.parse(text);
    }
}
