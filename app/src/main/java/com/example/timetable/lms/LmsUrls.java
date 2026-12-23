package com.example.timetable.lms;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.HttpUrl;

/** 토큰을 보내거나 파일을 받아도 되는 주소인지 판단하고, 목록의 다음 쪽 주소를 찾는다. */
final class LmsUrls {

    static final String PRODUCTION_BASE = "https://lms.suwon.ac.kr/";

    private static final String API_PATH = "/api/v1/";

    private final HttpUrl base;

    LmsUrls(HttpUrl base) {
        this.base = base;
    }

    boolean isLmsHost(HttpUrl url) {
        return hasBaseScheme(url)
                && url.host().equals(base.host())
                && url.port() == base.port();
    }

    boolean isLmsApi(HttpUrl url) {
        return isLmsHost(url) && url.encodedPath().startsWith(API_PATH);
    }

    boolean hasBaseScheme(HttpUrl url) {
        return url.scheme().equals(base.scheme());
    }

    HttpUrl activeCourses() {
        return base.resolve(API_PATH + "courses?enrollment_state=active&include[]=term&per_page=50");
    }

    HttpUrl assignments(long courseId) {
        return base.resolve(API_PATH + "courses/" + courseId
                + "/assignments?include[]=submission&per_page=50");
    }

    HttpUrl notices(long courseId) {
        return base.resolve(API_PATH + "courses/" + courseId
                + "/discussion_topics?only_announcements=true&per_page=50");
    }

    HttpUrl modules(long courseId) {
        return base.resolve(API_PATH + "courses/" + courseId + "/modules?per_page=50");
    }

    /** 브라우저로 여는 학습 목록 페이지. */
    HttpUrl modulesPage(long courseId) {
        return base.resolve("/courses/" + courseId + "/modules");
    }

    /** 첨부를 받기 시작할 주소. LMS 주소가 아니면 예외. */
    HttpUrl downloadStart(String address) throws BlockedAddressException {
        HttpUrl url = address == null ? null : HttpUrl.parse(address);
        if (url == null || !isLmsHost(url) || hasUserInfo(url)) {
            throw new BlockedAddressException();
        }
        return url;
    }

    /**
     * 첨부를 받다가 옮겨 갈 주소. 파일 저장소는 LMS 밖일 수 있어 호스트는 보지 않는다.
     *
     * @param location 응답의 Location. 없으면 null이고, 빈 값도 옮겨 갈 곳이 없는 것으로 본다
     */
    HttpUrl downloadMove(HttpUrl current, String location) throws BlockedAddressException {
        // "//다른사이트" 같은 짧은 주소가 있어서 완성한 뒤의 주소를 검사한다.
        boolean missing = location == null || location.trim().isEmpty();
        HttpUrl url = missing ? null : current.resolve(location);
        if (url == null || !hasBaseScheme(url) || hasUserInfo(url)) {
            throw new BlockedAddressException();
        }
        return url;
    }

    // "https://lms.suwon.ac.kr@evil.com"은 LMS처럼 보이지만 evil.com으로 간다.
    static boolean hasUserInfo(HttpUrl url) {
        return !url.encodedUsername().isEmpty() || !url.encodedPassword().isEmpty();
    }

    /**
     * 다음 쪽이 없으면 null. 다음 쪽이 LMS 주소가 아니면 예외.
     * 모양이 깨진 항목이 하나라도 있으면 마지막 쪽으로 착각하지 않게 예외를 던진다.
     */
    HttpUrl nextPage(List<String> linkHeaders) throws BlockedAddressException {
        HttpUrl next = null;
        for (String header : linkHeaders) {
            for (String link : splitOutsideBrackets(header, ',')) {
                if (link.trim().isEmpty()) continue; // 끝에 붙은 쉼표

                List<String> parts = splitOutsideBrackets(link, ';');
                String address = readAddress(parts.get(0).trim());
                if (hasNextRel(parts) && next == null) {
                    next = resolveApiAddress(address);
                }
            }
        }
        return next;
    }

    // "<주소>" 앞뒤에 다른 글자가 있으면 쉼표나 세미콜론이 잘못된 항목이다.
    private static String readAddress(String target) throws BlockedAddressException {
        if (!target.startsWith("<") || !target.endsWith(">")) {
            throw new BlockedAddressException();
        }
        String address = target.substring(1, target.length() - 1);
        boolean hasBracket = address.indexOf('<') >= 0 || address.indexOf('>') >= 0;
        if (hasBracket || address.trim().isEmpty()) {
            throw new BlockedAddressException();
        }
        return address;
    }

    private HttpUrl resolveApiAddress(String address) throws BlockedAddressException {
        // "//다른사이트" 같은 짧은 주소가 있어서 완성한 뒤의 주소를 검사한다.
        HttpUrl url = base.resolve(address);
        if (url == null || !isLmsApi(url)) {
            throw new BlockedAddressException();
        }
        return url;
    }

    private static boolean hasNextRel(List<String> parts) throws BlockedAddressException {
        // 0번은 주소이고 그 뒤가 rel="next" 같은 속성이다.
        for (int i = 1; i < parts.size(); i++) {
            String part = parts.get(i);
            int equals = part.indexOf('=');
            if (equals < 0) continue;

            String name = part.substring(0, equals).trim();
            if (name.equalsIgnoreCase("rel") && containsNext(part.substring(equals + 1))) {
                return true;
            }
        }
        return false;
    }

    // rel 값에는 "next last"처럼 여러 단어가 올 수 있다.
    private static boolean containsNext(String rawRel) throws BlockedAddressException {
        String rel = removeQuotes(rawRel.trim());
        // 따옴표나 쉼표가 빠져 다음 링크와 붙은 값이다. 무시하면 다음 쪽을 놓칠 수 있다.
        if (rel.indexOf('"') >= 0 || rel.indexOf('<') >= 0) {
            throw new BlockedAddressException();
        }
        for (String word : rel.split("\\s+")) {
            if (word.equalsIgnoreCase("next")) return true;
        }
        return false;
    }

    private static String removeQuotes(String value) {
        boolean quoted = value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"");
        return quoted ? value.substring(1, value.length() - 1) : value;
    }

    /** 주소({@code <...>})와 따옴표 안에 든 구분자는 건너뛰고 나눈다. */
    private static List<String> splitOutsideBrackets(String text, char separator) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') {
                i = endOfAddress(text, i);
            } else if (c == '"') {
                i = endOfQuote(text, i);
            } else if (c == separator) {
                parts.add(text.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(text.substring(start));
        return parts;
    }

    // 닫는 괄호가 없으면 제자리를 돌려준다. 뒤에 오는 rel을 주소로 삼키지 않기 위해서다.
    private static int endOfAddress(String text, int open) {
        int close = text.indexOf('>', open);
        int nextOpen = text.indexOf('<', open + 1);
        boolean closed = close >= 0 && (nextOpen < 0 || close < nextOpen);
        return closed ? close : open;
    }

    private static int endOfQuote(String text, int open) {
        for (int i = open + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++; // \" 는 따옴표의 끝이 아니다.
            } else if (c == '"') {
                return i;
            }
        }
        return open;
    }

    /** 문구에 주소를 넣지 않는다. 주소에 개인 정보나 임시 열쇠가 들어 있을 수 있다. */
    static final class BlockedAddressException extends IOException {
        BlockedAddressException() {
            super("허용하지 않는 주소입니다");
        }
    }
}
