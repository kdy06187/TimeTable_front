package com.example.timetable.dto;

import com.google.gson.annotations.SerializedName;

public enum Grade {
    @SerializedName("A+") A_PLUS("A+", 4.5, true),
    @SerializedName("A0") A_ZERO("A0", 4.0, true),
    @SerializedName("B+") B_PLUS("B+", 3.5, true),
    @SerializedName("B0") B_ZERO("B0", 3.0, true),
    @SerializedName("C+") C_PLUS("C+", 2.5, true),
    @SerializedName("C0") C_ZERO("C0", 2.0, true),
    @SerializedName("D+") D_PLUS("D+", 1.5, true),
    @SerializedName("D0") D_ZERO("D0", 1.0, true),
    @SerializedName("F")  F("F", 0.0, true),
    @SerializedName("P")  PASS("P", 0.0, false),
    @SerializedName("NP") NON_PASS("NP", 0.0, false);

    private final String letter;
    private final double score;
    private final boolean isCountedInGpa;

    Grade(String letter, double score,boolean isCountedInGpa){
        this.letter = letter;
        this.score = score;
        this.isCountedInGpa = isCountedInGpa;
    }
    public static Grade fromLetter(String letter){
        for(Grade grade : Grade.values()){
            if(grade.getLetter().equals(letter)){
                return grade;
            }
        }
        throw new IllegalArgumentException("잘못된 성적 데이터입니다."+letter);
    }
    public String getLetter() {
        return letter;
    }

    public double getScore() {
        return score;
    }

    public boolean isCountedInGpa() {
        return isCountedInGpa;
    }
}
