package com.example.timetable.viewmodel;

// LiveData로 한 번만 처리할 알림을 보낼 때 쓴다.
// 화면 회전 뒤 다시 구독해도 이미 보여 준 알림은 다시 뜨지 않는다.
public class Event<T> {
    private final T content;
    private boolean handled = false;

    public Event(T content) {
        this.content = content;
    }

    // 처음 부를 때만 값을 주고, 그다음부터는 null
    public T getContentIfNotHandled() {
        if (handled) {
            return null;
        }
        handled = true;
        return content;
    }

    // 처리 여부와 상관없이 값을 본다(테스트·디버깅용)
    public T peekContent() {
        return content;
    }
}
