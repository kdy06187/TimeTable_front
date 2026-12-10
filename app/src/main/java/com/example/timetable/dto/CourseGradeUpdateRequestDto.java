package com.example.timetable.dto;

import com.google.gson.TypeAdapter;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;

// 성적을 "미입력"으로 되돌릴 때 서버는 "letterGrade": null 키로 알아듣는다.
// 기본 Gson은 null 필드를 빼므로 이 DTO만 직접 쓴다(전역 serializeNulls는 다른 요청을 바꾼다).
@JsonAdapter(CourseGradeUpdateRequestDto.JsonAdapterKeepingNullGrade.class)
public class CourseGradeUpdateRequestDto {
    private final String letterGrade;
    private final Integer credit;
    private final Boolean isMajor;

    public CourseGradeUpdateRequestDto(String letterGrade, Integer credit, Boolean isMajor) {
        this.letterGrade = letterGrade;
        this.credit = credit;
        this.isMajor = isMajor;
    }

    public String getLetterGrade() {
        return letterGrade;
    }

    public Integer getCredit() {
        return credit;
    }

    public Boolean getIsMajor() {
        return isMajor;
    }

    static final class JsonAdapterKeepingNullGrade extends TypeAdapter<CourseGradeUpdateRequestDto> {
        @Override
        public void write(JsonWriter out, CourseGradeUpdateRequestDto dto) throws IOException {
            out.beginObject();
            writeNameEvenIfNull(out, "letterGrade", dto.letterGrade);
            out.name("credit").value(dto.credit);
            out.name("isMajor").value(dto.isMajor);
            out.endObject();
        }

        // JsonWriter는 serializeNulls가 꺼져 있으면 null 값 앞의 이름까지 지우므로 이 한 칸만 잠시 켠다.
        private static void writeNameEvenIfNull(JsonWriter out, String name, String value) throws IOException {
            boolean previous = out.getSerializeNulls();
            out.setSerializeNulls(true);
            out.name(name).value(value);
            out.setSerializeNulls(previous);
        }

        // 요청 전용이라 서버 응답을 이 형식으로 읽는 일은 없다.
        @Override
        public CourseGradeUpdateRequestDto read(JsonReader in) {
            throw new UnsupportedOperationException("요청 전용 DTO입니다.");
        }
    }
}
