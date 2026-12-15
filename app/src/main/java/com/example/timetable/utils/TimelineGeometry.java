package com.example.timetable.utils;

/**
 * 하루 타임라인의 픽셀 위치 계산. 분(0~1440)과 열 번호를 화면 좌표로 바꾼다.
 * 안드로이드에 기대지 않아 단위 테스트할 수 있다.
 */
public final class TimelineGeometry {

    private TimelineGeometry() {
    }

    /** 자정부터 minute분이 타임라인 맨 위에서 몇 px 아래인지. 범위 밖 분은 0~1440으로 맞춘다. */
    public static int yOfMinute(int minute, int hourHeightPx) {
        int clamped = Math.max(0, Math.min(DayTimeline.MINUTES_PER_DAY, minute));
        return clamped * hourHeightPx / 60;
    }

    /**
     * 블록 영역 안에서 column번 열의 왼쪽 끝. 다음 열의 왼쪽 끝이 이 열의 오른쪽 끝이 된다.
     * 나눗셈 나머지를 열마다 따로 버리지 않아 마지막 열이 영역 오른쪽 끝에 정확히 닿는다.
     */
    public static int columnLeft(int areaWidthPx, int column, int columnCount) {
        if (columnCount <= 0) return 0;
        return areaWidthPx * column / columnCount;
    }

    /** 왼쪽 시각 열 폭: 정해 둔 최소 폭과 "00:00" 글자 폭 + 여백 중 큰 쪽. 큰 글꼴에서 글자가 블록과 겹치지 않게 한다. */
    public static int labelColumnWidth(float labelTextWidthPx, int paddingPx, int minWidthPx) {
        int needed = (int) Math.ceil(labelTextWidthPx) + paddingPx * 2;
        return Math.max(minWidthPx, needed);
    }

    /** 제목 줄 수: 남은 높이에 들어가는 만큼(1~2줄). 한 줄도 안 들어가도 1줄은 보여 준다. */
    public static int titleMaxLines(int roomHeightPx, int titleLineHeightPx) {
        if (titleLineHeightPx <= 0) return 1;
        int fits = roomHeightPx / titleLineHeightPx;
        return Math.max(1, Math.min(2, fits));
    }

    /** 블록이 좁으면(minDetailWidthPx 미만) 높이와 관계없이 제목 1줄, 넓으면 높이에 들어가는 만큼(1~2줄). */
    public static int titleMaxLines(int blockWidthPx, int minDetailWidthPx,
                                    int roomHeightPx, int titleLineHeightPx) {
        if (blockWidthPx < minDetailWidthPx) return 1;
        return titleMaxLines(roomHeightPx, titleLineHeightPx);
    }

    /** 상세 줄(교시·시간·강의실)을 보여 줄지: 폭이 충분하고, 제목 한 줄 + 상세 한 줄이 들어갈 높이일 때만. */
    public static boolean showsDetail(int blockWidthPx, int blockHeightPx,
                                      int minDetailWidthPx, int neededHeightPx) {
        return blockWidthPx >= minDetailWidthPx && blockHeightPx >= neededHeightPx;
    }
}
