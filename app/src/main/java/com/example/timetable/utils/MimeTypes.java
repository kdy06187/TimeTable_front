package com.example.timetable.utils;

import java.util.List;

/** 파일 형식("image/png") 계산. */
public final class MimeTypes {

    private static final String ANY = "*/*";

    private MimeTypes() {
    }

    /** 여러 파일을 함께 나타내는 형식. 모두 같으면 그대로, 앞부분만 같으면 "image/*", 아니면 모든 형식. */
    public static String common(List<String> types) {
        if (types.isEmpty()) return ANY;
        String first = types.get(0);
        String group = groupOf(first);
        boolean allSame = true;
        for (String type : types) {
            if (!groupOf(type).equals(group)) return ANY;
            if (!type.equals(first)) allSame = false;
        }
        return allSame ? first : group + "/*";
    }

    private static String groupOf(String type) {
        int slash = type.indexOf('/');
        return slash < 0 ? type : type.substring(0, slash);
    }
}
