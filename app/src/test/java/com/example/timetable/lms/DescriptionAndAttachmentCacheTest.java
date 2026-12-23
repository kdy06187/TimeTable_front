package com.example.timetable.lms;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import okhttp3.HttpUrl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DescriptionAndAttachmentCacheTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private File cacheFolder;
    private LmsCacheStore cacheStore;
    private LmsMapper mapper;

    @Before
    public void setUp() throws Exception {
        cacheFolder = tempFolder.newFolder("lms");
        cacheStore = new LmsCacheStore(cacheFolder);
        mapper = new LmsMapper(new LmsUrls(HttpUrl.get(LmsUrls.PRODUCTION_BASE)));
    }

    @Test
    public void saveAndReadAssignments_roundTripsHtmlEmptyAndNullDescriptionsSeparately() {
        LmsModels.Assignment withHtml = new LmsModels.Assignment(
                101L, "보고서", 1798124399000L,
                "https://lms.suwon.ac.kr/courses/10/assignments/101",
                Collections.singletonList("online_upload"),
                LmsModels.Submission.NONE,
                "<p>분량은 3쪽 이내입니다.</p>");
        LmsModels.Assignment withEmpty = new LmsModels.Assignment(
                102L, "빈 설명 과제", null, null,
                Collections.emptyList(), LmsModels.Submission.NONE, "");
        LmsModels.Assignment withUnknown = new LmsModels.Assignment(
                103L, "옛 과제", null, null,
                Collections.emptyList(), LmsModels.Submission.NONE);

        LmsModels.Course course = new LmsModels.Course(
                10L, "자료구조", 1798000100000L, Arrays.asList(withHtml, withEmpty, withUnknown));
        assertTrue(cacheStore.saveAssignments(
                new LmsModels.AssignmentData(1798000200000L, Collections.singletonList(course))));

        LmsModels.AssignmentData loaded = cacheStore.readAssignments();
        assertNotNull(loaded);
        List<LmsModels.Assignment> items = loaded.findCourse(10L).assignments();
        assertEquals(3, items.size());
        assertEquals("<p>분량은 3쪽 이내입니다.</p>", items.get(0).descriptionHtml());
        assertEquals("", items.get(1).descriptionHtml());
        assertNull(items.get(2).descriptionHtml());
    }

    @Test
    public void readAssignments_keepsLegacyVersion2JsonWithoutDescriptionField() throws Exception {
        String legacyV2 = "{"
                + "\"version\":2,"
                + "\"fetchedAt\":1798000200000,"
                + "\"courses\":[{"
                + "\"id\":10,"
                + "\"name\":\"자료구조\","
                + "\"fetchedAt\":1798000100000,"
                + "\"assignments\":["
                + "{\"id\":101,\"name\":\"옛 과제\",\"submissionTypes\":[\"online_upload\"],"
                + "\"late\":false,\"excused\":false},"
                + "{\"id\":102,\"name\":\"null 설명 과제\",\"submissionTypes\":[],"
                + "\"late\":false,\"excused\":false,\"descriptionHtml\":null}"
                + "]}]}";
        writeText(new File(cacheFolder, "assignments.json"), legacyV2);

        LmsModels.AssignmentData loaded = cacheStore.readAssignments();
        assertNotNull(loaded);
        assertEquals(1798000200000L, loaded.fetchedAt());
        List<LmsModels.Assignment> items = loaded.findCourse(10L).assignments();
        assertEquals(2, items.size());
        assertEquals("옛 과제", items.get(0).name());
        assertNull(items.get(0).descriptionHtml());
        assertEquals("null 설명 과제", items.get(1).name());
        assertNull(items.get(1).descriptionHtml());
    }

    @Test
    public void mapAssignments_mapsDescriptionAndDistinguishesReceivedEmptyFromLegacyNull()
            throws Exception {
        LmsDtos.Assignment withBody = new LmsDtos.Assignment();
        withBody.id = 1L;
        withBody.name = "과제 1";
        withBody.description = "<p>설명 본문</p>";

        LmsDtos.Assignment withNull = new LmsDtos.Assignment();
        withNull.id = 2L;
        withNull.name = "과제 2";
        withNull.description = null;

        LmsDtos.Assignment withEmpty = new LmsDtos.Assignment();
        withEmpty.id = 3L;
        withEmpty.name = "과제 3";
        withEmpty.description = "";

        List<LmsModels.Assignment> mapped = mapper.toAssignments(
                Arrays.asList(withBody, withNull, withEmpty));

        assertEquals(3, mapped.size());
        assertEquals("<p>설명 본문</p>", mapped.get(0).descriptionHtml());
        assertEquals("", mapped.get(1).descriptionHtml());
        assertEquals("", mapped.get(2).descriptionHtml());
    }

    @Test
    public void saveAndReadNotices_roundTripsAttachmentListAndNullableFields() {
        LmsModels.Attachment full = new LmsModels.Attachment(
                501L, "강의계획서.pdf", 20480L,
                "https://lms.suwon.ac.kr/files/501/download?verifier=abc");
        LmsModels.Attachment unknownSize = new LmsModels.Attachment(
                502L, "참고자료.zip", null,
                "https://lms.suwon.ac.kr/files/502/download");
        LmsModels.Attachment unavailable = new LmsModels.Attachment(
                503L, "외부링크.pdf", null, null);

        LmsModels.Notice withAttachments = new LmsModels.Notice(
                201L, "첨부 공지", 1798000000000L, "<p>확인하세요.</p>", true,
                "https://lms.suwon.ac.kr/courses/10/discussion_topics/201",
                Arrays.asList(full, unknownSize, unavailable));
        LmsModels.Notice withoutAttachments = new LmsModels.Notice(
                202L, "일반 공지", null, "", false, null, Collections.emptyList());

        LmsModels.NoticeCourse course = new LmsModels.NoticeCourse(
                10L, "알고리즘", LmsModels.Term.UNKNOWN, 1798000100000L,
                Arrays.asList(withAttachments, withoutAttachments));
        assertTrue(cacheStore.saveNotices(
                new LmsModels.NoticeData(1798000200000L, Collections.singletonList(course))));

        LmsModels.NoticeData loaded = cacheStore.readNotices();
        assertNotNull(loaded);
        LmsModels.Notice loadedWith = loaded.find(10L, 201L).notice();
        assertTrue(loadedWith.hasAttachment());
        assertEquals(3, loadedWith.attachments().size());

        LmsModels.Attachment a0 = loadedWith.attachments().get(0);
        assertEquals(501L, a0.id());
        assertEquals("강의계획서.pdf", a0.name());
        assertEquals(Long.valueOf(20480L), a0.size());
        assertEquals("https://lms.suwon.ac.kr/files/501/download?verifier=abc", a0.url());

        LmsModels.Attachment a1 = loadedWith.attachments().get(1);
        assertEquals(502L, a1.id());
        assertEquals("참고자료.zip", a1.name());
        assertNull(a1.size());
        assertEquals("https://lms.suwon.ac.kr/files/502/download", a1.url());

        LmsModels.Attachment a2 = loadedWith.attachments().get(2);
        assertEquals(503L, a2.id());
        assertEquals("외부링크.pdf", a2.name());
        assertNull(a2.size());
        assertNull(a2.url());

        LmsModels.Notice loadedWithout = loaded.find(10L, 202L).notice();
        assertFalse(loadedWithout.hasAttachment());
        assertTrue(loadedWithout.attachments().isEmpty());
    }

    @Test
    public void readNotices_keepsLegacyVersion1JsonWithoutAttachmentsField() throws Exception {
        String legacyV1 = "{"
                + "\"version\":1,"
                + "\"fetchedAt\":1798000200000,"
                + "\"courses\":[{"
                + "\"id\":10,"
                + "\"name\":\"운영체제\","
                + "\"fetchedAt\":1798000100000,"
                + "\"notices\":["
                + "{\"id\":301,\"title\":\"첨부 있던 옛 공지\",\"messageHtml\":\"<p>본문</p>\","
                + "\"hasAttachment\":true},"
                + "{\"id\":302,\"title\":\"첨부 없던 옛 공지\",\"messageHtml\":\"\","
                + "\"hasAttachment\":false}"
                + "]}]}";
        writeText(new File(cacheFolder, "notices.json"), legacyV1);

        LmsModels.NoticeData loaded = cacheStore.readNotices();
        assertNotNull(loaded);

        LmsModels.Notice n301 = loaded.find(10L, 301L).notice();
        assertTrue(n301.hasAttachment());
        assertTrue(n301.attachments().isEmpty());
        assertTrue(NoticeRules.hasUnlistedAttachment(n301));

        LmsModels.Notice n302 = loaded.find(10L, 302L).notice();
        assertFalse(n302.hasAttachment());
        assertTrue(n302.attachments().isEmpty());
        assertFalse(NoticeRules.hasUnlistedAttachment(n302));
    }

    @Test
    public void readNotices_rejectsBrokenAttachmentEntriesAndAcceptsMissingOptionalFields()
            throws Exception {
        File file = new File(cacheFolder, "notices.json");
        String[] brokenAttachments = new String[]{
                noticeJsonWithAttachments("[null]"),
                noticeJsonWithAttachments("[{\"name\":\"a.pdf\"}]"),
                noticeJsonWithAttachments("[{\"id\":1}]")
        };
        for (String json : brokenAttachments) {
            writeText(file, json);
            assertNull(cacheStore.readNotices());
        }

        writeText(file, noticeJsonWithAttachments("[{\"id\":1,\"name\":\"only-required.pdf\"}]"));
        LmsModels.NoticeData loaded = cacheStore.readNotices();
        assertNotNull(loaded);
        LmsModels.Attachment attachment = loaded.find(10L, 1L).notice().attachments().get(0);
        assertEquals(1L, attachment.id());
        assertEquals("only-required.pdf", attachment.name());
        assertNull(attachment.size());
        assertNull(attachment.url());
    }

    @Test
    public void mapNotices_clearsAttachmentUrlOutsideLmsHostAndKeepsLmsHostUrl() throws Exception {
        LmsDtos.Notice notice = new LmsDtos.Notice();
        notice.id = 401L;
        notice.title = "외부 주소 테스트";
        notice.message = "<p>안내</p>";
        notice.attachments = Arrays.asList(
                attachmentDto(1L, "lms.pdf", null, 100L,
                        "https://lms.suwon.ac.kr/files/1/download?verifier=ok"),
                attachmentDto(2L, "external.pdf", null, 200L,
                        "https://other.example/files/2/download"),
                attachmentDto(3L, "http.pdf", null, 300L,
                        "http://lms.suwon.ac.kr/files/3/download"),
                attachmentDto(4L, "port.pdf", null, 400L,
                        "https://lms.suwon.ac.kr:8443/files/4/download"),
                attachmentDto(5L, "subdomain.pdf", null, 500L,
                        "https://lms.suwon.ac.kr.evil.com/files/5/download"),
                attachmentDto(6L, "spoof.pdf", null, 600L,
                        "https://lms.suwon.ac.kr@evil.com/files/6/download"),
                attachmentDto(7L, "script.pdf", null, 700L,
                        "javascript:alert(1)")
        );

        List<LmsModels.Notice> mapped = mapper.toNotices(Collections.singletonList(notice));
        assertEquals(1, mapped.size());
        List<LmsModels.Attachment> attachments = mapped.get(0).attachments();
        assertEquals(7, attachments.size());

        assertEquals("https://lms.suwon.ac.kr/files/1/download?verifier=ok",
                attachments.get(0).url());
        for (int i = 1; i < attachments.size(); i++) {
            assertNull("LMS 밖 주소는 null이어야 함: index=" + i, attachments.get(i).url());
            assertEquals(i + 1L, attachments.get(i).id());
        }
        assertTrue(NoticeRules.hasUnlistedAttachment(mapped.get(0)));
    }

    @Test
    public void mapNotices_keepsNoticeEvenWhenAttachmentsHaveMissingOrNullValues() throws Exception {
        LmsDtos.Notice notice = new LmsDtos.Notice();
        notice.id = 501L;
        notice.title = "불완전 첨부 공지";
        notice.message = "<p>공지는 남아야 합니다.</p>";
        notice.attachments = Arrays.asList(
                null,
                attachmentDto(null, "no-id.pdf", null, 100L,
                        "https://lms.suwon.ac.kr/files/1/download"),
                attachmentDto(2L, "   ", "  fallback.hwp  ", null,
                        "https://lms.suwon.ac.kr/files/2/download"),
                attachmentDto(3L, null, "   ", null, null),
                attachmentDto(4L, "정상.pdf", "ignored.pdf", 512L,
                        "https://lms.suwon.ac.kr/files/4/download")
        );

        List<LmsModels.Notice> mapped = mapper.toNotices(Collections.singletonList(notice));
        assertEquals(1, mapped.size());

        LmsModels.Notice result = mapped.get(0);
        assertEquals(501L, result.id());
        assertEquals("불완전 첨부 공지", result.title());
        assertTrue(result.hasAttachment());

        List<LmsModels.Attachment> attachments = result.attachments();
        assertEquals(5, attachments.size());

        assertEquals(0L, attachments.get(0).id());
        assertEquals("이름 없는 첨부 파일", attachments.get(0).name());
        assertNull(attachments.get(0).url());

        assertEquals(0L, attachments.get(1).id());
        assertEquals("이름 없는 첨부 파일", attachments.get(1).name());
        assertNull(attachments.get(1).url());

        assertEquals(2L, attachments.get(2).id());
        assertEquals("fallback.hwp", attachments.get(2).name());
        assertNull(attachments.get(2).size());
        assertEquals("https://lms.suwon.ac.kr/files/2/download", attachments.get(2).url());

        assertEquals(3L, attachments.get(3).id());
        assertEquals("이름 없는 첨부 파일", attachments.get(3).name());
        assertNull(attachments.get(3).size());
        assertNull(attachments.get(3).url());

        assertEquals(4L, attachments.get(4).id());
        assertEquals("정상.pdf", attachments.get(4).name());
        assertEquals(Long.valueOf(512L), attachments.get(4).size());
        assertEquals("https://lms.suwon.ac.kr/files/4/download", attachments.get(4).url());

        assertTrue(NoticeRules.hasUnlistedAttachment(result));
    }

    @Test
    public void hasUnlistedAttachment_coversAllAttachmentAvailabilityCases() {
        LmsModels.Attachment downloadable = new LmsModels.Attachment(
                1L, "ok.pdf", 100L, "https://lms.suwon.ac.kr/files/1/download");
        LmsModels.Attachment missingUrl = new LmsModels.Attachment(
                2L, "no-url.pdf", 100L, null);

        LmsModels.Notice noAttachment = new LmsModels.Notice(
                1L, "첨부 없음", null, "", false, null, Collections.emptyList());
        assertFalse(NoticeRules.hasUnlistedAttachment(noAttachment));

        LmsModels.Notice legacyWithAttachment = new LmsModels.Notice(
                2L, "목록 없는 옛 공지", null, "", true, null, Collections.emptyList());
        assertTrue(NoticeRules.hasUnlistedAttachment(legacyWithAttachment));

        LmsModels.Notice allDownloadable = new LmsModels.Notice(
                3L, "모두 받을 수 있음", null, "", true, null,
                Collections.singletonList(downloadable));
        assertFalse(NoticeRules.hasUnlistedAttachment(allDownloadable));

        LmsModels.Notice singleMissingUrl = new LmsModels.Notice(
                4L, "주소 없음", null, "", true, null,
                Collections.singletonList(missingUrl));
        assertTrue(NoticeRules.hasUnlistedAttachment(singleMissingUrl));

        LmsModels.Notice partiallyMissingUrl = new LmsModels.Notice(
                5L, "일부 주소 없음", null, "", true, null,
                Arrays.asList(downloadable, missingUrl));
        assertTrue(NoticeRules.hasUnlistedAttachment(partiallyMissingUrl));
    }

    @Test
    public void noticeClean_hidesLmsGuideOnlyWhenAttachmentsListedAndBodyHasNoUnsupportedContent() {
        LmsModels.Attachment downloadable = new LmsModels.Attachment(
                1L, "ok.pdf", 100L, "https://lms.suwon.ac.kr/files/1/download");
        LmsModels.Notice listed = new LmsModels.Notice(
                1L, "공지", null, "<p>일반 본문</p>", true, null,
                Collections.singletonList(downloadable));
        LmsModels.Notice unlisted = new LmsModels.Notice(
                2L, "옛 공지", null, "<p>일반 본문</p>", true, null,
                Collections.emptyList());

        assertFalse(NoticeRules.clean("<p>일반 본문</p>",
                NoticeRules.hasUnlistedAttachment(listed)).needsLms());
        assertTrue(NoticeRules.clean("<table><tr><td>표</td></tr></table>",
                NoticeRules.hasUnlistedAttachment(listed)).needsLms());
        assertTrue(NoticeRules.clean("<p>일반 본문</p>",
                NoticeRules.hasUnlistedAttachment(unlisted)).needsLms());
    }

    // ============================ 도우미 ============================

    private static LmsDtos.Attachment attachmentDto(Long id, String displayName, String filename,
                                                    Long size, String url) {
        LmsDtos.Attachment dto = new LmsDtos.Attachment();
        dto.id = id;
        dto.displayName = displayName;
        dto.filename = filename;
        dto.size = size;
        dto.url = url;
        return dto;
    }

    private static String noticeJsonWithAttachments(String attachmentsJson) {
        return "{\"version\":1,\"fetchedAt\":1000,\"courses\":[{"
                + "\"id\":10,\"name\":\"과목\",\"fetchedAt\":1000,\"notices\":[{"
                + "\"id\":1,\"title\":\"공지\",\"messageHtml\":\"\",\"hasAttachment\":true,"
                + "\"attachments\":" + attachmentsJson
                + "}]}]}";
    }

    private static void writeText(File file, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}
