package com.example.timetable.lms;

import com.example.timetable.lms.AssignmentRules.Status;
import com.example.timetable.lms.LmsModels.Assignment;
import com.example.timetable.lms.LmsModels.CourseAssignment;
import com.example.timetable.lms.LmsModels.Submission;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AssignmentRulesTest {

    private static final long NOW = 1_798_000_000_000L;
    private static final List<String> UPLOAD = Collections.singletonList("online_upload");

    @Test
    public void statusOf_classifiesAllSixStatuses() {
        Assignment excused = assignment(1L, NOW + 1000, UPLOAD,
                new Submission("unsubmitted", null, false, true));
        Assignment graded = assignment(2L, NOW + 1000, UPLOAD,
                new Submission("graded", NOW - 100, false, false));
        Assignment late = assignment(3L, NOW + 1000, UPLOAD,
                new Submission("submitted", NOW - 100, true, false));
        Assignment submitted = assignment(4L, NOW + 1000, UPLOAD,
                new Submission("submitted", NOW - 100, false, false));
        Assignment noSubmissionNone = assignment(5L, NOW + 1000,
                Collections.singletonList("none"), Submission.NONE);
        Assignment noSubmissionNotGraded = assignment(6L, NOW + 1000,
                Collections.singletonList("not_graded"), Submission.NONE);
        Assignment missing = assignment(7L, NOW + 1000, UPLOAD, Submission.NONE);

        assertEquals(Status.EXCUSED, AssignmentRules.statusOf(excused));
        assertEquals(Status.GRADED, AssignmentRules.statusOf(graded));
        assertEquals(Status.LATE, AssignmentRules.statusOf(late));
        assertEquals(Status.SUBMITTED, AssignmentRules.statusOf(submitted));
        assertEquals(Status.NO_SUBMISSION, AssignmentRules.statusOf(noSubmissionNone));
        assertEquals(Status.NO_SUBMISSION, AssignmentRules.statusOf(noSubmissionNotGraded));
        assertEquals(Status.MISSING, AssignmentRules.statusOf(missing));
    }

    @Test
    public void statusOf_appliesPriorityOrderWhenMultipleConditionsMatch() {
        Assignment excusedWinsAll = assignment(1L, NOW + 1000,
                Collections.singletonList("none"),
                new Submission("graded", NOW - 100, true, true));
        Assignment gradedBeatsLateAndNoSubmission = assignment(2L, NOW + 1000,
                Collections.singletonList("none"),
                new Submission("graded", NOW - 100, true, false));
        Assignment gradedWithoutSubmittedAt = assignment(3L, NOW + 1000, UPLOAD,
                new Submission("graded", null, false, false));
        Assignment lateBeatsSubmittedAndNoSubmission = assignment(4L, NOW + 1000,
                Collections.singletonList("none"),
                new Submission("unsubmitted", NOW - 100, true, false));
        Assignment submittedBeatsNoSubmission = assignment(5L, NOW + 1000,
                Collections.singletonList("not_graded"),
                new Submission(null, NOW - 100, false, false));

        assertEquals(Status.EXCUSED, AssignmentRules.statusOf(excusedWinsAll));
        assertEquals(Status.GRADED, AssignmentRules.statusOf(gradedBeatsLateAndNoSubmission));
        assertEquals(Status.GRADED, AssignmentRules.statusOf(gradedWithoutSubmittedAt));
        assertEquals(Status.LATE, AssignmentRules.statusOf(lateBeatsSubmittedAndNoSubmission));
        assertEquals(Status.SUBMITTED, AssignmentRules.statusOf(submittedBeatsNoSubmission));
    }

    @Test
    public void statusOf_handlesSubmissionTypeAndIncompleteSubmissionEdgeCases() {
        Assignment bothNonSubmitTypes = assignment(1L, NOW + 1000,
                Arrays.asList("none", "not_graded"), Submission.NONE);
        Assignment mixedWithUpload = assignment(2L, NOW + 1000,
                Arrays.asList("none", "online_upload"), Submission.NONE);
        Assignment emptyTypes = assignment(3L, NOW + 1000,
                Collections.emptyList(), Submission.NONE);
        // submittedAt이 없으면 지각·제출 표시가 있더라도 미제출로 본다.
        Assignment lateWithoutSubmittedAt = assignment(4L, NOW + 1000, UPLOAD,
                new Submission("unsubmitted", null, true, false));
        Assignment submittedWorkflowWithoutTimestamp = assignment(5L, NOW + 1000, UPLOAD,
                new Submission("submitted", null, false, false));

        assertEquals(Status.NO_SUBMISSION, AssignmentRules.statusOf(bothNonSubmitTypes));
        assertEquals(Status.MISSING, AssignmentRules.statusOf(mixedWithUpload));
        assertEquals(Status.MISSING, AssignmentRules.statusOf(emptyTypes));
        assertEquals(Status.MISSING, AssignmentRules.statusOf(lateWithoutSubmittedAt));
        assertEquals(Status.MISSING, AssignmentRules.statusOf(submittedWorkflowWithoutTimestamp));
    }

    @Test
    public void isOverdue_treatsDueEqualToNowAsOverdueAndNullAsNotOverdue() {
        Assignment past = assignment(1L, NOW - 1, UPLOAD, Submission.NONE);
        Assignment exactNow = assignment(2L, NOW, UPLOAD, Submission.NONE);
        Assignment upcoming = assignment(3L, NOW + 1, UPLOAD, Submission.NONE);
        Assignment noDue = assignment(4L, null, UPLOAD, Submission.NONE);

        assertTrue(AssignmentRules.isOverdue(past, NOW));
        assertTrue(AssignmentRules.isOverdue(exactNow, NOW));
        assertFalse(AssignmentRules.isOverdue(upcoming, NOW));
        assertFalse(AssignmentRules.isOverdue(noDue, NOW));
    }

    @Test
    public void sorted_ordersUpcomingAscendingThenOverdueDescendingThenNoDueDate() {
        CourseAssignment noDue = item(1L, "자료구조", assignment(1L, null, UPLOAD, Submission.NONE));
        CourseAssignment oldOverdue = item(1L, "자료구조",
                assignment(2L, NOW - 5000, UPLOAD, Submission.NONE));
        CourseAssignment farUpcoming = item(1L, "자료구조",
                assignment(3L, NOW + 5000, UPLOAD, Submission.NONE));
        CourseAssignment exactNow = item(1L, "자료구조",
                assignment(4L, NOW, UPLOAD, Submission.NONE));
        CourseAssignment nearUpcoming = item(1L, "자료구조",
                assignment(5L, NOW + 1, UPLOAD, Submission.NONE));
        CourseAssignment recentOverdue = item(1L, "자료구조",
                assignment(6L, NOW - 1, UPLOAD, Submission.NONE));

        List<CourseAssignment> sorted = AssignmentRules.sorted(
                Arrays.asList(noDue, oldOverdue, farUpcoming, exactNow, nearUpcoming, recentOverdue),
                false, NOW);

        assertEquals(Arrays.asList(5L, 3L, 4L, 6L, 2L, 1L), idsOf(sorted));
    }

    @Test
    public void sorted_breaksTiesByCourseNameThenAssignmentId() {
        CourseAssignment upB2 = item(2L, "창의설계", assignment(20L, NOW + 100, UPLOAD, Submission.NONE));
        CourseAssignment upA2 = item(1L, "자료구조", assignment(12L, NOW + 100, UPLOAD, Submission.NONE));
        CourseAssignment upA1 = item(1L, "자료구조", assignment(11L, NOW + 100, UPLOAD, Submission.NONE));

        CourseAssignment ovB1 = item(2L, "창의설계", assignment(30L, NOW - 100, UPLOAD, Submission.NONE));
        CourseAssignment ovA2 = item(1L, "자료구조", assignment(22L, NOW - 100, UPLOAD, Submission.NONE));
        CourseAssignment ovA1 = item(1L, "자료구조", assignment(21L, NOW - 100, UPLOAD, Submission.NONE));

        CourseAssignment ndB1 = item(2L, "창의설계", assignment(40L, null, UPLOAD, Submission.NONE));
        CourseAssignment ndA2 = item(1L, "자료구조", assignment(32L, null, UPLOAD, Submission.NONE));
        CourseAssignment ndA1 = item(1L, "자료구조", assignment(31L, null, UPLOAD, Submission.NONE));

        List<CourseAssignment> sorted = AssignmentRules.sorted(
                Arrays.asList(ndB1, ndA2, ndA1, ovB1, ovA2, ovA1, upB2, upA2, upA1),
                false, NOW);

        assertEquals(Arrays.asList(11L, 12L, 20L, 21L, 22L, 30L, 31L, 32L, 40L), idsOf(sorted));
    }

    @Test
    public void sorted_onlyMissingTrue_keepsOnlyMissingAcrossAllDueGroups() {
        List<CourseAssignment> all = Arrays.asList(
                item(1L, "자료구조", assignment(1L, NOW + 100, UPLOAD, Submission.NONE)),
                item(1L, "자료구조", assignment(2L, NOW, UPLOAD, Submission.NONE)),
                item(1L, "자료구조", assignment(3L, null, UPLOAD, Submission.NONE)),
                item(1L, "자료구조", assignment(4L, NOW + 50, UPLOAD,
                        new Submission("submitted", NOW - 10, false, false))),
                item(1L, "자료구조", assignment(5L, NOW + 60, UPLOAD,
                        new Submission("submitted", NOW - 10, true, false))),
                item(1L, "자료구조", assignment(6L, NOW + 70, UPLOAD,
                        new Submission("graded", NOW - 10, false, false))),
                item(1L, "자료구조", assignment(7L, NOW + 80, UPLOAD,
                        new Submission("unsubmitted", null, false, true))),
                item(1L, "자료구조", assignment(8L, NOW + 90,
                        Collections.singletonList("none"), Submission.NONE))
        );

        List<CourseAssignment> filtered = AssignmentRules.sorted(all, true, NOW);

        assertEquals(Arrays.asList(1L, 2L, 3L), idsOf(filtered));
    }

    @Test
    public void sorted_onlyMissingFalse_keepsAllStatusesWithoutMutatingInput() {
        CourseAssignment later = item(1L, "자료구조", assignment(2L, NOW + 200,
                Collections.singletonList("none"), Submission.NONE));
        CourseAssignment earlier = item(1L, "자료구조", assignment(1L, NOW + 100, UPLOAD,
                new Submission("submitted", NOW - 10, false, false)));
        List<CourseAssignment> input = new ArrayList<>(Arrays.asList(later, earlier));

        List<CourseAssignment> sorted = AssignmentRules.sorted(input, false, NOW);

        assertEquals(Arrays.asList(1L, 2L), idsOf(sorted));
        assertEquals(Arrays.asList(2L, 1L), idsOf(input));
        assertTrue(AssignmentRules.sorted(Collections.emptyList(), true, NOW).isEmpty());
    }

    @Test
    public void countUpcomingMissing_countsOnlyMissingWithDueAfterNow() {
        List<CourseAssignment> all = Arrays.asList(
                item(1L, "자료구조", assignment(1L, NOW + 1, UPLOAD, Submission.NONE)),
                item(1L, "자료구조", assignment(2L, NOW + 5000, UPLOAD, Submission.NONE)),
                item(1L, "자료구조", assignment(3L, NOW, UPLOAD, Submission.NONE)),
                item(1L, "자료구조", assignment(4L, NOW - 1, UPLOAD, Submission.NONE)),
                item(1L, "자료구조", assignment(5L, null, UPLOAD, Submission.NONE)),
                item(1L, "자료구조", assignment(6L, NOW + 100, UPLOAD,
                        new Submission("submitted", NOW - 10, false, false))),
                item(1L, "자료구조", assignment(7L, NOW + 200, UPLOAD,
                        new Submission("submitted", NOW - 10, true, false))),
                item(1L, "자료구조", assignment(8L, NOW + 300, UPLOAD,
                        new Submission("graded", NOW - 10, false, false))),
                item(1L, "자료구조", assignment(9L, NOW + 400, UPLOAD,
                        new Submission("unsubmitted", null, false, true))),
                item(1L, "자료구조", assignment(10L, NOW + 500,
                        Collections.singletonList("none"), Submission.NONE))
        );

        assertEquals(2, AssignmentRules.countUpcomingMissing(all, NOW));
        assertEquals(0, AssignmentRules.countUpcomingMissing(Collections.emptyList(), NOW));
    }

    private static Assignment assignment(long id, Long dueAt, List<String> submissionTypes,
                                         Submission submission) {
        return new Assignment(id, "과제 " + id, dueAt, null, submissionTypes, submission);
    }

    private static CourseAssignment item(long courseId, String courseName, Assignment assignment) {
        return new CourseAssignment(courseId, courseName, assignment);
    }

    private static List<Long> idsOf(List<CourseAssignment> items) {
        List<Long> ids = new ArrayList<>();
        for (CourseAssignment item : items) {
            ids.add(item.assignment().id());
        }
        return ids;
    }
}
