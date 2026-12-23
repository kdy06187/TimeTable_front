package com.example.timetable.lms;

import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import okhttp3.HttpUrl;

/**
 * LMS 응답을 앱의 자료로 바꾼다. 번호가 없거나 과제 시각을 읽지 못하면 그 항목만 빼지 않고 예외를 던진다.
 * 조용히 빼면 과제가 없는 것처럼 보이기 때문이다.
 */
final class LmsMapper {

    static final String UNNAMED_COURSE = "이름 없는 과목";
    static final String UNNAMED_ASSIGNMENT = "이름 없는 과제";
    static final String UNTITLED_NOTICE = "제목 없는 공지";
    static final String UNNAMED_ATTACHMENT = "이름 없는 첨부 파일";
    static final String UNNAMED_MODULE = "이름 없는 목록";

    private final LmsUrls urls;

    LmsMapper(LmsUrls urls) {
        this.urls = urls;
    }

    /** 볼 수 있는 과목만, 아직 과제를 받지 않은 상태로 돌려준다. */
    static List<LmsModels.Course> toCourses(List<LmsDtos.Course> dtos) throws ParseException {
        // 쪽을 넘기는 사이 자료가 밀리면 같은 번호가 두 번 온다.
        Map<Long, LmsModels.Course> byId = new LinkedHashMap<>();
        for (LmsDtos.Course dto : dtos) {
            if (dto == null) throw missingValue();
            long id = requireId(dto.id);
            if (Boolean.TRUE.equals(dto.accessRestrictedByDate) || byId.containsKey(id)) continue;
            LmsModels.Course course =
                    LmsModels.Course.neverReceived(id, nameOr(dto.name, UNNAMED_COURSE));
            byId.put(id, course.withTerm(toTerm(dto.term)));
        }
        return new ArrayList<>(byId.values());
    }

    private static LmsModels.Term toTerm(LmsDtos.Term dto) {
        if (dto == null) return LmsModels.Term.UNKNOWN;
        return new LmsModels.Term(dto.id, nameOr(dto.name, null),
                readableTimeOrNull(dto.startAt), readableTimeOrNull(dto.endAt));
    }

    // 학기 날짜와 공지 게시일은 참고용이라, 읽지 못한다고 전체를 실패로 만들지 않는다.
    private static Long readableTimeOrNull(String text) {
        try {
            return timeOrNull(text);
        } catch (ParseException e) {
            return null;
        }
    }

    List<LmsModels.Assignment> toAssignments(List<LmsDtos.Assignment> dtos) throws ParseException {
        Map<Long, LmsModels.Assignment> byId = new LinkedHashMap<>();
        for (LmsDtos.Assignment dto : dtos) {
            if (dto == null) throw missingValue();
            LmsModels.Assignment assignment = toAssignment(dto);
            if (!byId.containsKey(assignment.id())) byId.put(assignment.id(), assignment);
        }
        return new ArrayList<>(byId.values());
    }

    private LmsModels.Assignment toAssignment(LmsDtos.Assignment dto) throws ParseException {
        return new LmsModels.Assignment(
                requireId(dto.id),
                nameOr(dto.name, UNNAMED_ASSIGNMENT),
                timeOrNull(dto.dueAt),
                lmsPageOrNull(dto.htmlUrl),
                withoutNulls(dto.submissionTypes),
                toSubmission(dto.submission),
                dto.description == null ? "" : dto.description);
    }

    private static LmsModels.Submission toSubmission(LmsDtos.Submission dto)
            throws ParseException {
        if (dto == null) return LmsModels.Submission.NONE;
        return new LmsModels.Submission(
                dto.workflowState,
                timeOrNull(dto.submittedAt),
                Boolean.TRUE.equals(dto.late),
                Boolean.TRUE.equals(dto.excused));
    }

    List<LmsModels.Notice> toNotices(List<LmsDtos.Notice> dtos) throws ParseException {
        Map<Long, LmsModels.Notice> byId = new LinkedHashMap<>();
        for (LmsDtos.Notice dto : dtos) {
            if (dto == null) throw missingValue();
            LmsModels.Notice notice = toNotice(dto);
            if (!byId.containsKey(notice.id())) byId.put(notice.id(), notice);
        }
        return new ArrayList<>(byId.values());
    }

    private LmsModels.Notice toNotice(LmsDtos.Notice dto) throws ParseException {
        return new LmsModels.Notice(
                requireId(dto.id),
                nameOr(dto.title, UNTITLED_NOTICE),
                readableTimeOrNull(dto.postedAt),
                dto.message == null ? "" : dto.message,
                dto.attachments != null && !dto.attachments.isEmpty(),
                lmsPageOrNull(dto.htmlUrl),
                toAttachments(dto.attachments));
    }

    // 첨부 하나가 이상해도 공지는 보여야 한다. 그런 첨부는 빼지 않고 "받을 수 없음"으로 남긴다.
    private List<LmsModels.Attachment> toAttachments(List<LmsDtos.Attachment> dtos) {
        if (dtos == null) return Collections.emptyList();
        List<LmsModels.Attachment> result = new ArrayList<>();
        for (LmsDtos.Attachment dto : dtos) {
            if (dto == null || dto.id == null) {
                result.add(new LmsModels.Attachment(0, UNNAMED_ATTACHMENT, null, null));
                continue;
            }
            String name = nameOr(dto.displayName, nameOr(dto.filename, UNNAMED_ATTACHMENT));
            result.add(new LmsModels.Attachment(dto.id, name, dto.size, lmsPageOrNull(dto.url)));
        }
        return result;
    }

    static List<LmsModels.Module> toModules(List<LmsDtos.Module> dtos) throws ParseException {
        Map<Long, LmsModels.Module> byId = new LinkedHashMap<>();
        for (LmsDtos.Module dto : dtos) {
            if (dto == null) throw missingValue();
            long id = requireId(dto.id);
            if (!byId.containsKey(id)) {
                byId.put(id, new LmsModels.Module(id, nameOr(dto.name, UNNAMED_MODULE)));
            }
        }
        return new ArrayList<>(byId.values());
    }

    private static long requireId(Long id) throws ParseException {
        if (id == null) throw missingValue();
        return id;
    }

    private static ParseException missingValue() {
        return new ParseException("LMS 응답에 꼭 필요한 값이 없습니다", 0);
    }

    private static String nameOr(String name, String fallback) {
        return name == null || name.trim().isEmpty() ? fallback : name.trim();
    }

    private static Long timeOrNull(String text) throws ParseException {
        return text == null ? null : LmsTime.parse(text);
    }

    private String lmsPageOrNull(String address) {
        HttpUrl url = address == null ? null : HttpUrl.parse(address);
        boolean allowed = url != null && urls.isLmsHost(url) && !LmsUrls.hasUserInfo(url);
        return allowed ? url.toString() : null;
    }

    private static List<String> withoutNulls(Collection<String> values) {
        if (values == null) return Collections.emptyList();
        List<String> result = new ArrayList<>(values);
        result.removeAll(Collections.singleton(null));
        return result;
    }
}
