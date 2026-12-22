package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** 자료함 이름의 규칙. */
public final class LibraryNames {

    static final int MAX_TYPED_LENGTH = 60;
    static final int MAX_FILE_NAME_LENGTH = 100;
    static final String NAMELESS_FILE = "이름 없는 파일";

    private static final int MAX_DISK_EXTENSION_LENGTH = 10;
    // 점이나 경로 글자가 끼어들 틈이 없는 모양만 디스크 이름으로 인정한다.
    private static final Pattern DISK_NAME =
            Pattern.compile("[A-Za-z0-9-]{1,64}(\\.[A-Za-z0-9]{1,10})?");
    // 여는 앱에서 스크립트를 실행하거나 앱을 설치할 수 있는 종류
    private static final Set<String> RISKY_EXTENSIONS =
            new HashSet<>(Arrays.asList("html", "htm", "shtml", "xhtml", "xht", "svg", "svgz",
                    "apk"));

    private LibraryNames() {
    }

    /** 밖에서 온 파일 이름을 화면에 보일 이름으로 다듬는다. */
    public static String cleanIncoming(String raw) {
        String name = trim(removeUnsafe(raw == null ? "" : raw, true));
        if (name.isEmpty() || isOnlyDots(name)) return NAMELESS_FILE;
        return fit(name, extensionOf(name), "", MAX_FILE_NAME_LENGTH);
    }

    /**
     * 사용자가 입력한 이름을 확인한다.
     *
     * @param extension 사용자가 바꿀 수 없는 확장자. 없으면 빈 글자
     * @param maxLength 확장자를 뺀 길이
     */
    static String checkTyped(String typed, String extension, int maxLength) {
        String name = trim(removeUnsafe(typed, false));
        if (name.isEmpty()) throw new LibraryException(Reason.NAME_EMPTY);
        if (name.length() > maxLength) throw new LibraryException(Reason.NAME_TOO_LONG);
        String fullName = name + extension;
        if (name.contains("/") || name.contains("\\") || isOnlyDots(fullName)) {
            throw new LibraryException(Reason.NAME_INVALID);
        }
        return fullName;
    }

    /** 이미 있는 이름이면 확장자 앞에 (2), (3)…을 붙인다. */
    static String freeName(String name, Set<String> taken) {
        return numbered(name, extensionOf(name), taken);
    }

    /** 이미 있는 이름이면 끝에 (2), (3)…을 붙인다. "1. 중간고사"의 점은 확장자가 아니다. */
    static String freeFolderName(String name, Set<String> taken) {
        return numbered(name, "", taken);
    }

    private static String numbered(String name, String extension, Set<String> taken) {
        String candidate = name;
        for (int number = 2; taken.contains(candidate); number++) {
            candidate = fit(name, extension, " (" + number + ")", MAX_FILE_NAME_LENGTH);
        }
        return candidate;
    }

    /** ".pdf"처럼 점을 포함한다. 없으면 빈 글자이고, ".gitignore"도 확장자가 없는 것으로 본다. */
    public static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        boolean hasExtension = dot > 0 && dot < fileName.length() - 1;
        return hasExtension ? fileName.substring(dot) : "";
    }

    /** 파일 이름에서 사용자가 바꿀 수 있는 부분. */
    public static String withoutExtension(String fileName) {
        return fileName.substring(0, fileName.length() - extensionOf(fileName).length());
    }

    /** 열기 전에 받은 곳을 믿는지 물어봐야 하는 종류인지. */
    public static boolean isRisky(String fileName) {
        return RISKY_EXTENSIONS.contains(plainExtensionOf(fileName));
    }

    /**
     * 점 없이 영문 소문자와 숫자만 남긴 확장자. 없으면 빈 글자.
     * 디스크 이름, 파일 종류, 열기 전 확인이 모두 이것을 써야 "apk" 뒤에 보이지 않는 글자를 숨겨도
     * 확인을 피하지 못한다.
     */
    public static String plainExtensionOf(String fileName) {
        String extension = extensionOf(fileName).toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
        int end = Math.min(extension.length(), MAX_DISK_EXTENSION_LENGTH);
        return extension.substring(0, end);
    }

    static String diskName(String id, String fileName) {
        String extension = plainExtensionOf(fileName);
        return extension.isEmpty() ? id : id + "." + extension;
    }

    static boolean isDiskName(String text) {
        return text != null && DISK_NAME.matcher(text).matches();
    }

    /** 숫자는 크기로 비교해 "2주차"가 "10주차"보다 앞에 온다. */
    static int compareNatural(String a, String b) {
        int i = 0;
        int j = 0;
        while (i < a.length() && j < b.length()) {
            int result;
            if (isDigit(a.charAt(i)) && isDigit(b.charAt(j))) {
                int endA = endOfDigits(a, i);
                int endB = endOfDigits(b, j);
                result = compareNumbers(a.substring(i, endA), b.substring(j, endB));
                i = endA;
                j = endB;
            } else {
                // 한글은 유니코드 순서가 곧 가나다순이다.
                result = Character.compare(Character.toLowerCase(a.charAt(i)),
                        Character.toLowerCase(b.charAt(j)));
                i++;
                j++;
            }
            if (result != 0) return result;
        }
        int byRest = Integer.compare(a.length() - i, b.length() - j);
        return byRest != 0 ? byRest : a.compareTo(b);
    }

    // 자릿수가 아주 긴 숫자도 있을 수 있어 정수로 바꾸지 않고 비교한다.
    private static int compareNumbers(String a, String b) {
        String numberA = a.replaceFirst("^0+", "");
        String numberB = b.replaceFirst("^0+", "");
        int byLength = Integer.compare(numberA.length(), numberB.length());
        return byLength != 0 ? byLength : numberA.compareTo(numberB);
    }

    private static int endOfDigits(String text, int start) {
        int end = start;
        while (end < text.length() && isDigit(text.charAt(end))) end++;
        return end;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static String removeUnsafe(String raw, boolean removeSlashes) {
        // 맥에서 온 이름은 한글 자모가 풀려 있어, 합쳐야 같은 이름인지 비교할 수 있다.
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC);
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            boolean slash = c == '/' || c == '\\';
            if (!isInvisible(c) && !(removeSlashes && slash)) result.appendCodePoint(c);
            i += Character.charCount(c);
        }
        return result.toString();
    }

    private static boolean isInvisible(int c) {
        switch (Character.getType(c)) {
            case Character.CONTROL:
            case Character.LINE_SEPARATOR:
            case Character.PARAGRAPH_SEPARATOR:
            case Character.SURROGATE:
                return true;
            case Character.FORMAT:
                // 글자 방향을 바꿔 확장자를 속이는 문자가 여기에 든다. 이모지를 잇는 문자만 남긴다.
                return c != 0x200D;
            default:
                return false;
        }
    }

    // String.trim()은 전각 공백 같은 유니코드 공백을 남긴다.
    private static String trim(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && isSpace(text.charAt(start))) start++;
        while (end > start && isSpace(text.charAt(end - 1))) end--;
        return text.substring(start, end);
    }

    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static boolean isOnlyDots(String name) {
        return name.replace(".", "").isEmpty();
    }

    /** 확장자와 덧붙일 글자를 살리고 앞부분을 줄여 길이를 맞춘다. */
    private static String fit(String name, String extension, String suffix, int maxLength) {
        // 확장자가 터무니없이 길면 이름의 일부로 보고 함께 자른다.
        if (extension.length() > maxLength / 2) return fit(name, "", suffix, maxLength);
        String stem = name.substring(0, name.length() - extension.length());
        int room = maxLength - suffix.length() - extension.length();
        return cut(stem, room) + suffix + extension;
    }

    private static String cut(String text, int maxLength) {
        if (text.length() <= maxLength) return text;
        // 이모지의 반쪽만 남지 않게 한다.
        boolean splitsPair = Character.isHighSurrogate(text.charAt(maxLength - 1));
        return trim(text.substring(0, splitsPair ? maxLength - 1 : maxLength));
    }
}
