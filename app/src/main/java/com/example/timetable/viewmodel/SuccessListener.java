package com.example.timetable.viewmodel;

/** 서버 요청이 성공했을 때만 불린다. 실패는 ViewModel의 오류 알림이 맡는다. */
public interface SuccessListener<T> {
    void onSuccess(T result);
}
