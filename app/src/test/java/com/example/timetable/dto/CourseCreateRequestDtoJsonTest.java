package com.example.timetable.dto;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CourseCreateRequestDtoJsonTest {

    private final Gson gson = new Gson();

    // credit이 3이면 JSON에 "credit":3으로 직렬화된다.
    @Test
    public void toJson_includesCreditWhenCreditIsThree() {
        List<CourseTimeDto> times = Collections.singletonList(new CourseTimeDto(1, 540, 630));
        CourseCreateRequestDto dto = new CourseCreateRequestDto(
                "2026-1", "자료구조", "홍길동", "공학관 101", false, 3, times
        );

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertTrue(obj.has("credit"));
        assertEquals(3, obj.get("credit").getAsInt());
        assertTrue(json.contains("\"credit\":3"));
    }

    // credit이 null이면 JSON에 "credit" 키가 포함되지 않는다.
    @Test
    public void toJson_omitsCreditKeyWhenCreditIsNull() {
        List<CourseTimeDto> times = Collections.singletonList(new CourseTimeDto(1, 540, 630));
        CourseCreateRequestDto dto = new CourseCreateRequestDto(
                "2026-1", "자료구조", "홍길동", "공학관 101", false, null, times
        );

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertFalse(obj.has("credit"));
        assertFalse(json.contains("\"credit\""));
    }

    // 6인자 생성자로 만든 객체는 credit이 null이며 JSON에서도 "credit" 키가 빠진다.
    @Test
    public void sixArgConstructor_setsCreditToNull() {
        List<CourseTimeDto> times = Collections.singletonList(new CourseTimeDto(2, 600, 690));
        CourseCreateRequestDto dto = new CourseCreateRequestDto(
                "2026-1", "운영체제", "이교수", "공학관 202", false, times
        );

        assertNull(dto.getCredit());

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);
        assertFalse(obj.has("credit"));
    }

    // 온라인 과목에 빈 times 리스트를 넣으면 JSON에 "times":[]로 직렬화된다.
    @Test
    public void toJson_serializesEmptyTimesAsEmptyArrayForOnlineCourse() {
        CourseCreateRequestDto dto = new CourseCreateRequestDto(
                "2026-1", "온라인 특강", "박교수", "", true, 2, Collections.<CourseTimeDto>emptyList()
        );

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertTrue(obj.has("times"));
        assertTrue(obj.get("times").isJsonArray());
        assertEquals(0, obj.getAsJsonArray("times").size());
        assertTrue(json.contains("\"times\":[]"));
    }

    // isOnline 필드는 직렬화 시 JSON 키 이름이 "isOnline"으로 유지된다.
    @Test
    public void toJson_usesIsOnlineAsJsonKeyName() {
        CourseCreateRequestDto dto = new CourseCreateRequestDto(
                "2026-1", "온라인 특강", "박교수", "", true, 3, Collections.<CourseTimeDto>emptyList()
        );

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertTrue(obj.has("isOnline"));
        assertTrue(obj.get("isOnline").getAsBoolean());
        assertFalse(obj.has("online"));
        assertTrue(json.contains("\"isOnline\":true"));
    }
}
