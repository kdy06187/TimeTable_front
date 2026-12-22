package com.example.timetable.lms;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import okhttp3.HttpUrl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LmsUrlsTest {

    private final LmsUrls urls = new LmsUrls(HttpUrl.get(LmsUrls.PRODUCTION_BASE));

    @Test
    public void isLmsHost_allowsProductionOriginAndExplicitDefaultPort() {
        assertTrue(urls.isLmsHost(HttpUrl.get("https://lms.suwon.ac.kr/")));
        assertTrue(urls.isLmsHost(HttpUrl.get("https://lms.suwon.ac.kr/api/v1/courses")));
        assertTrue(urls.isLmsHost(HttpUrl.get("https://lms.suwon.ac.kr:443/api/v1/courses")));
    }

    @Test
    public void isLmsHost_rejectsDifferentHostSchemePortSubdomainAndUserInfoSpoof() {
        assertFalse(urls.isLmsHost(HttpUrl.get("https://example.com/api/v1/courses")));
        assertFalse(urls.isLmsHost(HttpUrl.get("http://lms.suwon.ac.kr/api/v1/courses")));
        assertFalse(urls.isLmsHost(HttpUrl.get("https://lms.suwon.ac.kr:8443/api/v1/courses")));
        assertFalse(urls.isLmsHost(HttpUrl.get("https://lms.suwon.ac.kr.evil.com/api/v1/courses")));
        assertFalse(urls.isLmsHost(HttpUrl.get("https://evil-lms.suwon.ac.kr/api/v1/courses")));
        assertFalse(urls.isLmsHost(HttpUrl.get("https://lms.suwon.ac.kr@evil.com/api/v1/courses")));
    }

    @Test
    public void isLmsApi_allowsApiV1PathOnly() {
        assertTrue(urls.isLmsApi(HttpUrl.get("https://lms.suwon.ac.kr/api/v1/")));
        assertTrue(urls.isLmsApi(HttpUrl.get("https://lms.suwon.ac.kr/api/v1/courses")));
    }

    @Test
    public void isLmsApi_rejectsOutsideApiPathAndPathTraversal() {
        assertFalse(urls.isLmsApi(HttpUrl.get("https://lms.suwon.ac.kr/login")));
        assertFalse(urls.isLmsApi(HttpUrl.get("https://lms.suwon.ac.kr/api/v1x/courses")));
        assertFalse(urls.isLmsApi(HttpUrl.get("https://lms.suwon.ac.kr/api/v1/../../login")));
        assertFalse(urls.isLmsApi(HttpUrl.get("http://lms.suwon.ac.kr/api/v1/courses")));
        assertFalse(urls.isLmsApi(HttpUrl.get("https://evil.com/api/v1/courses")));
    }

    @Test
    public void nextPage_returnsNullWhenNoNextLink() throws Exception {
        assertNull(urls.nextPage(Collections.emptyList()));
        assertNull(urls.nextPage(Collections.singletonList(
                "<https://lms.suwon.ac.kr/api/v1/courses?page=1>; rel=\"current\", "
                        + "<https://lms.suwon.ac.kr/api/v1/courses?page=1>; rel=\"last\""
        )));
    }

    @Test
    public void nextPage_parsesMultipleEntriesOnSingleHeader() throws Exception {
        String header = "<https://lms.suwon.ac.kr/api/v1/courses?page=1>; rel=\"current\", "
                + "<https://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=\"next\", "
                + "<https://lms.suwon.ac.kr/api/v1/courses?page=5>; rel=\"last\"";

        HttpUrl next = urls.nextPage(Collections.singletonList(header));

        assertEquals(HttpUrl.get("https://lms.suwon.ac.kr/api/v1/courses?page=2"), next);
    }

    @Test
    public void nextPage_parsesMultipleHeaderLines() throws Exception {
        HttpUrl next = urls.nextPage(Arrays.asList(
                "<https://lms.suwon.ac.kr/api/v1/courses?page=1>; rel=\"current\"",
                "<https://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=\"next\"",
                "<https://lms.suwon.ac.kr/api/v1/courses?page=4>; rel=\"last\""
        ));

        assertEquals(HttpUrl.get("https://lms.suwon.ac.kr/api/v1/courses?page=2"), next);
    }

    @Test
    public void nextPage_parsesUnquotedCaseInsensitiveAndMultiValueRel() throws Exception {
        HttpUrl expected = HttpUrl.get("https://lms.suwon.ac.kr/api/v1/courses?page=2");

        assertEquals(expected, urls.nextPage(Collections.singletonList(
                "<https://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=next"
        )));
        assertEquals(expected, urls.nextPage(Collections.singletonList(
                "<https://lms.suwon.ac.kr/api/v1/courses?page=2>; REL=\"Next\""
        )));
        assertEquals(expected, urls.nextPage(Collections.singletonList(
                "<https://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=\"next last\""
        )));
    }

    @Test
    public void nextPage_preservesCommasAndSemicolonsInsideAddress() throws Exception {
        String target = "https://lms.suwon.ac.kr/api/v1/courses?include[]=term,teachers&filter=a;b&page=2";
        String header = "<https://lms.suwon.ac.kr/api/v1/courses?page=1>; rel=\"current\", "
                + "<" + target + ">; rel=\"next\"";

        HttpUrl next = urls.nextPage(Collections.singletonList(header));

        assertEquals(HttpUrl.get(target), next);
    }

    @Test
    public void nextPage_resolvesRelativeApiPath() throws Exception {
        HttpUrl next = urls.nextPage(Collections.singletonList(
                "</api/v1/courses?page=2>; rel=\"next\""
        ));

        assertEquals(HttpUrl.get("https://lms.suwon.ac.kr/api/v1/courses?page=2"), next);
    }

    @Test
    public void nextPage_blocksProtocolRelativeExternalHttpAndOutsideApiTargets() {
        assertNextPageBlocked("<//evil.com/api/v1/x>; rel=\"next\"", "evil.com");
        assertNextPageBlocked("<https://evil.com/api/v1/courses?page=2>; rel=\"next\"", "evil.com");
        assertNextPageBlocked("<http://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=\"next\"", "lms.suwon.ac.kr");
        assertNextPageBlocked("<https://lms.suwon.ac.kr/login?secret=1>; rel=\"next\"", "secret=1");
        assertNextPageBlocked("</api/v1/../../login?secret=2>; rel=\"next\"", "secret=2");
    }

    @Test
    public void nextPage_throwsWhenNextLinkIsMalformed() {
        assertNextPageBlocked("<https://lms.suwon.ac.kr/api/v1/courses?page=2; rel=\"next\"", "lms.suwon.ac.kr");
        assertNextPageBlocked("https://lms.suwon.ac.kr/api/v1/courses?page=2; rel=\"next\"", "lms.suwon.ac.kr");
        assertNextPageBlocked("<https://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=\"next", "lms.suwon.ac.kr");
        assertNextPageBlocked("<http://[::1>; rel=\"next\"", "::1");
    }

    @Test
    public void nextPage_throwsOnBrokenDelimitersEmptyAddressAndDuplicateBrackets() {
        assertNextPageBlocked("<https://lms.suwon.ac.kr/api/v1/courses?page=2>, rel=\"next\"", "lms.suwon.ac.kr");
        assertNextPageBlocked("<https://lms.suwon.ac.kr/api/v1/courses?page=2> rel=\"next\"", "lms.suwon.ac.kr");
        assertNextPageBlocked("<>; rel=\"next\"", "rel");
        assertNextPageBlocked("<a> <b>; rel=\"next\"", "<a>");
        assertNextPageBlocked(
                "<https://lms.suwon.ac.kr/api/v1/courses?page=1> <https://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=\"next\"",
                "lms.suwon.ac.kr");
    }

    @Test
    public void nextPage_allowsTrailingCommaAndBlankHeader() throws Exception {
        HttpUrl expected = HttpUrl.get("https://lms.suwon.ac.kr/api/v1/courses?page=2");

        assertEquals(expected, urls.nextPage(Collections.singletonList(
                "<https://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=\"next\","
        )));
        assertEquals(expected, urls.nextPage(Collections.singletonList(
                "<https://lms.suwon.ac.kr/api/v1/courses?page=1>; rel=\"current\", "
                        + "<https://lms.suwon.ac.kr/api/v1/courses?page=2>; rel=\"next\", "
        )));
        assertNull(urls.nextPage(Collections.singletonList("")));
        assertNull(urls.nextPage(Collections.singletonList("   ")));
    }

    private void assertNextPageBlocked(String linkHeader, String forbiddenInMessage) {
        try {
            urls.nextPage(Collections.singletonList(linkHeader));
            fail("BlockedAddressException should be thrown for: " + linkHeader);
        } catch (LmsUrls.BlockedAddressException expected) {
            assertNotNull(expected.getMessage());
            assertFalse(expected.getMessage().contains(forbiddenInMessage));
            assertFalse(expected.getMessage().contains("http://"));
            assertFalse(expected.getMessage().contains("https://"));
        }
    }
}
