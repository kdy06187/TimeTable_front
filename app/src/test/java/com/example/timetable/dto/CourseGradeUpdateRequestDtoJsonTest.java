package com.example.timetable.dto;

import com.example.timetable.entity.Course;
import com.example.timetable.mapper.CourseMapper;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CourseGradeUpdateRequestDtoJsonTest {

    private final Gson gson = new Gson();

    // letterGrade가 null이면 JSON에 "letterGrade":null 키가 반드시 포함된다.
    @Test
    public void toJson_includesNullLetterGradeKeyWhenLetterGradeIsNull() {
        CourseGradeUpdateRequestDto dto = new CourseGradeUpdateRequestDto(null, 3, true);

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertTrue(obj.has("letterGrade"));
        assertTrue(obj.get("letterGrade").isJsonNull());
        assertTrue(json.contains("\"letterGrade\":null"));
    }

    // letterGrade에 값이 있으면 해당 문자열 값으로 직렬화된다.
    @Test
    public void toJson_serializesLetterGradeValueWhenPresent() {
        CourseGradeUpdateRequestDto dto = new CourseGradeUpdateRequestDto("A+", 3, false);

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertTrue(obj.has("letterGrade"));
        assertEquals("A+", obj.get("letterGrade").getAsString());
        assertTrue(json.contains("\"letterGrade\":\"A+\""));
    }

    // credit과 isMajor 필드가 지정된 키 이름과 값으로 직렬화된다.
    @Test
    public void toJson_serializesCreditAndIsMajorFields() {
        CourseGradeUpdateRequestDto majorDto = new CourseGradeUpdateRequestDto("B+", 3, true);
        String majorJson = gson.toJson(majorDto);
        JsonObject majorObj = gson.fromJson(majorJson, JsonObject.class);

        assertTrue(majorObj.has("credit"));
        assertEquals(3, majorObj.get("credit").getAsInt());
        assertTrue(majorObj.has("isMajor"));
        assertTrue(majorObj.get("isMajor").getAsBoolean());
        assertFalse(majorObj.has("major"));

        CourseGradeUpdateRequestDto nonMajorDto = new CourseGradeUpdateRequestDto("P", 2, false);
        String nonMajorJson = gson.toJson(nonMajorDto);
        JsonObject nonMajorObj = gson.fromJson(nonMajorJson, JsonObject.class);

        assertEquals(2, nonMajorObj.get("credit").getAsInt());
        assertFalse(nonMajorObj.get("isMajor").getAsBoolean());
    }

    // credit이 null이면 생략되고 letterGrade만 null 키로 남는다.
    @Test
    public void toJson_omitsNullCreditWhileKeepingNullLetterGrade() {
        CourseGradeUpdateRequestDto dto = new CourseGradeUpdateRequestDto(null, null, false);

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertTrue(obj.has("letterGrade"));
        assertTrue(obj.get("letterGrade").isJsonNull());
        assertFalse(obj.has("credit"));
        assertTrue(obj.has("isMajor"));
        assertFalse(obj.get("isMajor").getAsBoolean());
    }

    // 성적이 미입력인 Course를 매핑해 직렬화하면 "letterGrade":null 키가 포함된다.
    @Test
    public void toJson_includesNullLetterGradeWhenMappedFromUnenteredCourse() {
        Course course = new Course(1L, "2026-1", "자료구조", "홍길동", "공학관 101", 3, true, false, null, null);
        CourseGradeUpdateRequestDto dto = CourseMapper.EntityToGradeUpdateRequestDto(course);

        assertNull(dto.getLetterGrade());

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertTrue(obj.has("letterGrade"));
        assertTrue(obj.get("letterGrade").isJsonNull());
        assertEquals(3, obj.get("credit").getAsInt());
        assertTrue(obj.get("isMajor").getAsBoolean());
    }

    // 성적이 입력된 Course를 매핑해 직렬화하면 해당 성적 문자열이 직렬화된다.
    @Test
    public void toJson_serializesGradeLetterWhenMappedFromGradedCourse() {
        Course course = new Course(1L, "2026-1", "알고리즘", "김교수", "공학관 201", 3, false, false, Grade.NON_PASS, null);
        CourseGradeUpdateRequestDto dto = CourseMapper.EntityToGradeUpdateRequestDto(course);

        String json = gson.toJson(dto);
        JsonObject obj = gson.fromJson(json, JsonObject.class);

        assertEquals("NP", obj.get("letterGrade").getAsString());
        assertEquals(3, obj.get("credit").getAsInt());
        assertFalse(obj.get("isMajor").getAsBoolean());
    }

    // 같은 Gson 인스턴스로 직렬화해도 CourseCreateRequestDto의 null 필드 생략 동작은 유지된다.
    @Test
    public void toJson_keepsNullOmissionBehaviorForCourseCreateRequestDto() {
        String patchJson = gson.toJson(new CourseGradeUpdateRequestDto(null, 3, true));
        assertTrue(patchJson.contains("\"letterGrade\":null"));

        List<CourseTimeDto> times = Collections.singletonList(new CourseTimeDto(1, 540, 630));
        CourseCreateRequestDto createDto = new CourseCreateRequestDto(
                "2026-1", "자료구조", "홍길동", "공학관 101", false, null, times
        );

        String createJson = gson.toJson(createDto);
        JsonObject createObj = gson.fromJson(createJson, JsonObject.class);

        assertFalse(createObj.has("credit"));
        assertFalse(createJson.contains("\"credit\""));
    }
}
