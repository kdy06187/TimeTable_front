package com.example.timetable.lms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 화면과 저장소가 함께 쓰는 LMS 자료. 모두 바뀌지 않는 값이라 스레드끼리 그대로 넘겨도 된다. */
public final class LmsModels {

    /** 받은 시각 자리에 쓰며, 아직 한 번도 받지 못했다는 뜻이다. */
    public static final long NEVER = 0;

    private LmsModels() {
    }

    public static final class Assignment {
        private final long id;
        private final String name;
        private final Long dueAt;
        private final String htmlUrl;
        private final List<String> submissionTypes;
        private final Submission submission;
        private final String descriptionHtml;

        /** 설명을 아직 받지 않은 과제. */
        public Assignment(long id, String name, Long dueAt, String htmlUrl,
                          List<String> submissionTypes, Submission submission) {
            this(id, name, dueAt, htmlUrl, submissionTypes, submission, null);
        }

        public Assignment(long id, String name, Long dueAt, String htmlUrl,
                          List<String> submissionTypes, Submission submission,
                          String descriptionHtml) {
            this.id = id;
            this.name = name;
            this.dueAt = dueAt;
            this.htmlUrl = htmlUrl;
            this.submissionTypes = copyOf(submissionTypes);
            this.submission = submission;
            this.descriptionHtml = descriptionHtml;
        }

        public long id() {
            return id;
        }

        public String name() {
            return name;
        }

        /** 마감일이 없으면 null. */
        public Long dueAt() {
            return dueAt;
        }

        /** LMS 주소가 아니면 null. */
        public String htmlUrl() {
            return htmlUrl;
        }

        public List<String> submissionTypes() {
            return submissionTypes;
        }

        public Submission submission() {
            return submission;
        }

        /**
         * LMS가 준 그대로의 HTML. 보이기 전에 NoticeRules.clean을 거친다.
         * 받았는데 비어 있으면 빈 글자, 예전 앱이 저장해 설명이 있는지 모르면 null.
         */
        public String descriptionHtml() {
            return descriptionHtml;
        }
    }

    public static final class Submission {
        /** 제출 정보가 오지 않은 과제에 쓴다. */
        public static final Submission NONE = new Submission(null, null, false, false);

        private final String workflowState;
        private final Long submittedAt;
        private final boolean late;
        private final boolean excused;

        public Submission(String workflowState, Long submittedAt, boolean late, boolean excused) {
            this.workflowState = workflowState;
            this.submittedAt = submittedAt;
            this.late = late;
            this.excused = excused;
        }

        /** LMS가 상태를 주지 않았으면 null. */
        public String workflowState() {
            return workflowState;
        }

        /** 제출하지 않았으면 null. */
        public Long submittedAt() {
            return submittedAt;
        }

        public boolean late() {
            return late;
        }

        public boolean excused() {
            return excused;
        }
    }

    /** 학기. LMS가 어떤 값을 비워 둘지 몰라 모두 null일 수 있다. */
    public static final class Term {
        public static final Term UNKNOWN = new Term(null, null, null, null);

        private final Long id;
        private final String name;
        private final Long startAt;
        private final Long endAt;

        public Term(Long id, String name, Long startAt, Long endAt) {
            this.id = id;
            this.name = name;
            this.startAt = startAt;
            this.endAt = endAt;
        }

        public Long id() {
            return id;
        }

        public String name() {
            return name;
        }

        public Long startAt() {
            return startAt;
        }

        public Long endAt() {
            return endAt;
        }
    }

    /** 과제든 공지든, 한 과목에서 받은 자료가 공통으로 가진 값. */
    public interface CourseInfo {
        long id();

        String name();

        /** 모르면 Term.UNKNOWN. null은 아니다. */
        Term term();

        long fetchedAt();

        /** false이면 내용이 없는 것이 아니라 있는지 모르는 것이다. */
        default boolean isReceived() {
            return fetchedAt() != NEVER;
        }
    }

    /** 활성 과목 전체에서 받은 자료. 과제와 공지가 같은 기준으로 받은 시각과 빠진 과목을 따진다. */
    public abstract static class FetchedCourses<C extends CourseInfo> {
        private final long fetchedAt;
        private final List<C> courses;

        FetchedCourses(long fetchedAt, List<C> courses) {
            this.fetchedAt = fetchedAt;
            this.courses = copyOf(courses);
        }

        /** 과목을 끝까지 돌며 받은 마지막 시각. 없으면 NEVER. */
        public long fetchedAt() {
            return fetchedAt;
        }

        public List<C> courses() {
            return courses;
        }

        /** 보여 줄 것이 있는지. 활성 과목이 0개인 것도 제대로 받은 결과다. */
        public boolean hasReceived() {
            if (courses.isEmpty()) return true;
            for (C course : courses) {
                if (course.isReceived()) return true;
            }
            return false;
        }

        /** 받은 과목들의 시각 중 가장 오래된 것. 받은 과목이 없으면 전체 받은 시각. */
        public long oldestFetchedAt() {
            long oldest = Long.MAX_VALUE;
            for (C course : courses) {
                if (course.isReceived()) oldest = Math.min(oldest, course.fetchedAt());
            }
            return oldest == Long.MAX_VALUE ? fetchedAt : oldest;
        }

        public List<String> neverReceivedNames() {
            List<String> names = new ArrayList<>();
            for (C course : courses) {
                if (!course.isReceived()) names.add(course.name());
            }
            return names;
        }

        /** 없으면 null. */
        public C findCourse(long courseId) {
            for (C course : courses) {
                if (course.id() == courseId) return course;
            }
            return null;
        }
    }

    /** 과목 하나와 그 과제들. */
    public static final class Course implements CourseInfo {
        private final long id;
        private final String name;
        private final Term term;
        private final long fetchedAt;
        private final List<Assignment> assignments;

        /** 학기를 모르는 과목. 알면 withTerm으로 더한다. */
        public Course(long id, String name, long fetchedAt, List<Assignment> assignments) {
            this(id, name, Term.UNKNOWN, fetchedAt, assignments);
        }

        private Course(long id, String name, Term term, long fetchedAt,
                       List<Assignment> assignments) {
            this.id = id;
            this.name = name;
            this.term = term;
            this.fetchedAt = fetchedAt;
            this.assignments = copyOf(assignments);
        }

        public static Course neverReceived(long id, String name) {
            return new Course(id, name, NEVER, Collections.emptyList());
        }

        public Course withTerm(Term newTerm) {
            return new Course(id, name, newTerm, fetchedAt, assignments);
        }

        public Course withAssignments(long newFetchedAt, List<Assignment> newAssignments) {
            return new Course(id, name, term, newFetchedAt, newAssignments);
        }

        @Override
        public long id() {
            return id;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public Term term() {
            return term;
        }

        @Override
        public long fetchedAt() {
            return fetchedAt;
        }

        public List<Assignment> assignments() {
            return assignments;
        }
    }

    /** 활성 과목 전체와 그 과제들. */
    public static final class AssignmentData extends FetchedCourses<Course> {

        public AssignmentData(long fetchedAt, List<Course> courses) {
            super(fetchedAt, courses);
        }

        public List<CourseAssignment> allAssignments() {
            List<CourseAssignment> all = new ArrayList<>();
            for (Course course : courses()) {
                for (Assignment assignment : course.assignments()) {
                    all.add(new CourseAssignment(course.id(), course.name(), assignment));
                }
            }
            return all;
        }

        /** 없으면 null. */
        public CourseAssignment find(long courseId, long assignmentId) {
            for (CourseAssignment item : allAssignments()) {
                if (item.courseId() == courseId && item.assignment().id() == assignmentId) {
                    return item;
                }
            }
            return null;
        }
    }

    /** 여러 과목을 섞어 보여 줄 때 어느 과목의 과제인지 함께 들고 다닌다. */
    public static final class CourseAssignment {
        private final long courseId;
        private final String courseName;
        private final Assignment assignment;

        public CourseAssignment(long courseId, String courseName, Assignment assignment) {
            this.courseId = courseId;
            this.courseName = courseName;
            this.assignment = assignment;
        }

        public long courseId() {
            return courseId;
        }

        public String courseName() {
            return courseName;
        }

        public Assignment assignment() {
            return assignment;
        }
    }

    /** "전체" 보기에서 한 과목 아래 모아 보일 과제들. */
    public static final class CourseSection {
        private final long courseId;
        private final String courseName;
        private final List<CourseAssignment> assignments;

        public CourseSection(long courseId, String courseName,
                             List<CourseAssignment> assignments) {
            this.courseId = courseId;
            this.courseName = courseName;
            this.assignments = copyOf(assignments);
        }

        public long courseId() {
            return courseId;
        }

        public String courseName() {
            return courseName;
        }

        public List<CourseAssignment> assignments() {
            return assignments;
        }
    }

    // ============================ 공지 ============================

    public static final class Notice {
        private final long id;
        private final String title;
        private final Long postedAt;
        private final String messageHtml;
        private final boolean hasAttachment;
        private final String htmlUrl;
        private final List<Attachment> attachments;

        /** 첨부 목록을 모르는 공지. */
        public Notice(long id, String title, Long postedAt, String messageHtml,
                      boolean hasAttachment, String htmlUrl) {
            this(id, title, postedAt, messageHtml, hasAttachment, htmlUrl,
                    Collections.emptyList());
        }

        public Notice(long id, String title, Long postedAt, String messageHtml,
                      boolean hasAttachment, String htmlUrl, List<Attachment> attachments) {
            this.id = id;
            this.title = title;
            this.postedAt = postedAt;
            this.messageHtml = messageHtml;
            this.hasAttachment = hasAttachment;
            this.htmlUrl = htmlUrl;
            this.attachments = copyOf(attachments);
        }

        public long id() {
            return id;
        }

        public String title() {
            return title;
        }

        /** 게시 시각이 없거나 읽지 못했으면 null. */
        public Long postedAt() {
            return postedAt;
        }

        /** LMS가 준 그대로의 HTML. 보이기 전에 NoticeRules.clean을 거친다. 없으면 빈 글자. */
        public String messageHtml() {
            return messageHtml;
        }

        public boolean hasAttachment() {
            return hasAttachment;
        }

        /** LMS 주소가 아니면 null. */
        public String htmlUrl() {
            return htmlUrl;
        }

        /** 예전 앱이 저장한 공지는 첨부가 있어도 비어 있을 수 있다. */
        public List<Attachment> attachments() {
            return attachments;
        }
    }

    /** 공지에 붙은 파일 하나. */
    public static final class Attachment {
        private final long id;
        private final String name;
        private final Long size;
        private final String url;

        public Attachment(long id, String name, Long size, String url) {
            this.id = id;
            this.name = name;
            // 음수는 있을 수 없는 크기라 모르는 것으로 본다.
            this.size = size != null && size < 0 ? null : size;
            this.url = url;
        }

        public long id() {
            return id;
        }

        public String name() {
            return name;
        }

        /** 바이트 수. LMS가 알려 주지 않았으면 null. */
        public Long size() {
            return size;
        }

        /** 앱에서 받을 수 없으면 null. 임시 열쇠가 들어 있을 수 있어 화면이나 로그에 쓰지 않는다. */
        public String url() {
            return url;
        }
    }

    /** 과목 하나와 그 공지들. */
    public static final class NoticeCourse implements CourseInfo {
        private final long id;
        private final String name;
        private final Term term;
        private final long fetchedAt;
        private final List<Notice> notices;

        public NoticeCourse(long id, String name, Term term, long fetchedAt,
                            List<Notice> notices) {
            this.id = id;
            this.name = name;
            this.term = term;
            this.fetchedAt = fetchedAt;
            this.notices = copyOf(notices);
        }

        public NoticeCourse withTerm(Term newTerm) {
            return new NoticeCourse(id, name, newTerm, fetchedAt, notices);
        }

        @Override
        public long id() {
            return id;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public Term term() {
            return term;
        }

        @Override
        public long fetchedAt() {
            return fetchedAt;
        }

        public List<Notice> notices() {
            return notices;
        }
    }

    /** 활성 과목 전체와 그 공지들. */
    public static final class NoticeData extends FetchedCourses<NoticeCourse> {

        public NoticeData(long fetchedAt, List<NoticeCourse> courses) {
            super(fetchedAt, courses);
        }

        public List<CourseNotice> allNotices() {
            List<CourseNotice> all = new ArrayList<>();
            for (NoticeCourse course : courses()) {
                for (Notice notice : course.notices()) {
                    all.add(new CourseNotice(course.id(), course.name(), notice));
                }
            }
            return all;
        }

        /** 없으면 null. */
        public CourseNotice find(long courseId, long noticeId) {
            for (CourseNotice item : allNotices()) {
                if (item.courseId() == courseId && item.notice().id() == noticeId) return item;
            }
            return null;
        }
    }

    /** 여러 과목을 섞어 보여 줄 때 어느 과목의 공지인지 함께 들고 다닌다. */
    public static final class CourseNotice {
        private final long courseId;
        private final String courseName;
        private final Notice notice;

        public CourseNotice(long courseId, String courseName, Notice notice) {
            this.courseId = courseId;
            this.courseName = courseName;
            this.notice = notice;
        }

        public long courseId() {
            return courseId;
        }

        public String courseName() {
            return courseName;
        }

        public Notice notice() {
            return notice;
        }
    }

    /** 한 과목 아래 모아 보일 공지들. */
    public static final class NoticeSection {
        private final long courseId;
        private final String courseName;
        private final List<CourseNotice> notices;

        public NoticeSection(long courseId, String courseName, List<CourseNotice> notices) {
            this.courseId = courseId;
            this.courseName = courseName;
            this.notices = copyOf(notices);
        }

        public long courseId() {
            return courseId;
        }

        public String courseName() {
            return courseName;
        }

        public List<CourseNotice> notices() {
            return notices;
        }
    }

    // ============================ 학습 목록 ============================

    /** 학습 목록의 묶음 하나. 보통 한 주차다. */
    public static final class Module {
        private final long id;
        private final String name;

        public Module(long id, String name) {
            this.id = id;
            this.name = name;
        }

        public long id() {
            return id;
        }

        public String name() {
            return name;
        }
    }

    /** 한 과목에서 받은 학습 목록. LMS에서 보이는 순서 그대로다. */
    public static final class CourseModules {
        private final long courseId;
        private final long fetchedAt;
        private final List<Module> modules;

        public CourseModules(long courseId, long fetchedAt, List<Module> modules) {
            this.courseId = courseId;
            this.fetchedAt = fetchedAt;
            this.modules = copyOf(modules);
        }

        public long courseId() {
            return courseId;
        }

        public long fetchedAt() {
            return fetchedAt;
        }

        public List<Module> modules() {
            return modules;
        }
    }

    private static <T> List<T> copyOf(List<T> items) {
        return Collections.unmodifiableList(new ArrayList<>(items));
    }
}
