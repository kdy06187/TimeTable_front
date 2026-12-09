package com.example.timetable.utils;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CreditChoiceTest {

    // labels()는 맨 앞 "선택"과 1~4 학점 문자열 배열을 반환한다.
    @Test
    public void labels_returnsSelectAndCreditsOneToFour() {
        assertArrayEquals(
                new String[]{"선택", "1", "2", "3", "4"},
                CreditChoice.labels()
        );
    }

    // isValid()는 1~4 학점에 대해 참을 반환한다.
    @Test
    public void isValid_returnsTrueForCreditsOneToFour() {
        for (int credit = 1; credit <= 4; credit++) {
            assertTrue(CreditChoice.isValid(credit));
        }
    }

    // isValid()는 null, 0, 5, -1에 대해 거짓을 반환한다.
    @Test
    public void isValid_returnsFalseForNullAndOutOfRangeValues() {
        assertFalse(CreditChoice.isValid(null));
        assertFalse(CreditChoice.isValid(0));
        assertFalse(CreditChoice.isValid(5));
        assertFalse(CreditChoice.isValid(-1));
    }

    // positionOf()는 null·0·5·-1을 0으로, 1~4 학점을 1~4 위치로 변환한다.
    @Test
    public void positionOf_mapsInvalidToZeroAndValidCreditsToOneThroughFour() {
        assertEquals(0, CreditChoice.positionOf(null));
        assertEquals(0, CreditChoice.positionOf(0));
        assertEquals(0, CreditChoice.positionOf(5));
        assertEquals(0, CreditChoice.positionOf(-1));

        for (int credit = 1; credit <= 4; credit++) {
            assertEquals(credit, CreditChoice.positionOf(credit));
        }
    }

    // creditAt()은 0과 범위 밖 위치에 null을, 1~4 위치에 1~4 학점을 반환한다.
    @Test
    public void creditAt_returnsNullForZeroOrOutOfRangeAndCreditForOneThroughFour() {
        assertNull(CreditChoice.creditAt(0));
        assertNull(CreditChoice.creditAt(-1));
        assertNull(CreditChoice.creditAt(5));
        assertNull(CreditChoice.creditAt(100));

        for (int position = 1; position <= 4; position++) {
            assertEquals(Integer.valueOf(position), CreditChoice.creditAt(position));
        }
    }

    // positionOf()와 creditAt()은 서로의 결과를 원래 값으로 되돌린다.
    @Test
    public void positionOfAndCreditAt_areInversesOfEachOther() {
        for (int credit = 1; credit <= 4; credit++) {
            int position = CreditChoice.positionOf(credit);
            assertEquals(Integer.valueOf(credit), CreditChoice.creditAt(position));
        }

        for (int position = 1; position <= 4; position++) {
            Integer credit = CreditChoice.creditAt(position);
            assertEquals(position, CreditChoice.positionOf(credit));
        }

        assertNull(CreditChoice.creditAt(CreditChoice.positionOf(null)));
        assertEquals(CreditChoice.NOT_SELECTED, CreditChoice.positionOf(CreditChoice.creditAt(0)));
    }
}
