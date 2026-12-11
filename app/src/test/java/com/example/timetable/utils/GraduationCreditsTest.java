package com.example.timetable.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GraduationCreditsTest {

    private static final String EXPECTED_EMPTY_MESSAGE = "졸업 학점을 입력해 주세요.";
    private static final String EXPECTED_INVALID_MESSAGE = "졸업 학점은 1~300 사이의 정수로 입력해 주세요.";

    @Test
    public void defaultValue_is130() {
        assertEquals(130, GraduationCredits.DEFAULT);
        assertEquals(1, GraduationCredits.MIN);
        assertEquals(300, GraduationCredits.MAX);
    }

    @Test
    public void isInRange_normalValue_returnsTrue() {
        assertTrue(GraduationCredits.isInRange(130));
        assertTrue(GraduationCredits.isInRange(140));
    }

    @Test
    public void isInRange_minBoundary1_returnsTrue() {
        assertTrue(GraduationCredits.isInRange(1));
    }

    @Test
    public void isInRange_maxBoundary300_returnsTrue() {
        assertTrue(GraduationCredits.isInRange(300));
    }

    @Test
    public void isInRange_belowMin0_returnsFalse() {
        assertFalse(GraduationCredits.isInRange(0));
    }

    @Test
    public void isInRange_aboveMax301_returnsFalse() {
        assertFalse(GraduationCredits.isInRange(301));
    }

    @Test
    public void isInRange_negativeValue_returnsFalse() {
        assertFalse(GraduationCredits.isInRange(-1));
        assertFalse(GraduationCredits.isInRange(Integer.MIN_VALUE));
    }

    @Test
    public void validate_normalValue130_returnsNull() {
        assertNull(GraduationCredits.validate("130"));
    }

    @Test
    public void validate_minBoundary1_returnsNull() {
        assertNull(GraduationCredits.validate("1"));
    }

    @Test
    public void validate_maxBoundary300_returnsNull() {
        assertNull(GraduationCredits.validate("300"));
    }

    @Test
    public void validate_leadingAndTrailingSpaces_returnsNull() {
        assertNull(GraduationCredits.validate("  130  "));
        assertNull(GraduationCredits.validate("\t140\n"));
    }

    @Test
    public void validate_belowMin0_returnsInvalidMessage() {
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("0"));
    }

    @Test
    public void validate_aboveMax301_returnsInvalidMessage() {
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("301"));
    }

    @Test
    public void validate_emptyString_returnsEmptyMessage() {
        assertEquals(EXPECTED_EMPTY_MESSAGE, GraduationCredits.validate(""));
    }

    @Test
    public void validate_spacesOnly_returnsEmptyMessage() {
        assertEquals(EXPECTED_EMPTY_MESSAGE, GraduationCredits.validate("   "));
        assertEquals(EXPECTED_EMPTY_MESSAGE, GraduationCredits.validate(" \t\n "));
    }

    @Test
    public void validate_nullInput_returnsEmptyMessage() {
        assertEquals(EXPECTED_EMPTY_MESSAGE, GraduationCredits.validate(null));
    }

    @Test
    public void validate_negativeNumber_returnsInvalidMessage() {
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("-1"));
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("-130"));
    }

    @Test
    public void validate_plusSignNumber_returnsInvalidMessage() {
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("+130"));
    }

    @Test
    public void validate_decimalNumber_returnsInvalidMessage() {
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("130.5"));
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("130.0"));
    }

    @Test
    public void validate_nonNumericLetters_returnsInvalidMessage() {
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("abc"));
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("130학점"));
    }

    @Test
    public void validate_internalSpace_returnsInvalidMessage() {
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("1 30"));
    }

    @Test
    public void validate_veryLongNumber_returnsInvalidMessage() {
        // int 범위를 넘는 긴 숫자는 예외 없이 잘못된 값으로 안내한다.
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("99999999999999999999"));
    }

    @Test
    public void validate_fullWidthDigits_returnsInvalidMessage() {
        assertEquals(EXPECTED_INVALID_MESSAGE, GraduationCredits.validate("１３０"));
    }

    @Test
    public void parse_normalValue_returnsInt() {
        assertEquals(130, GraduationCredits.parse("130"));
        assertEquals(140, GraduationCredits.parse("140"));
    }

    @Test
    public void parse_minAndMaxBoundaries_returnsInt() {
        assertEquals(1, GraduationCredits.parse("1"));
        assertEquals(300, GraduationCredits.parse("300"));
    }

    @Test
    public void parse_leadingAndTrailingSpaces_ignoresSpaces() {
        assertEquals(130, GraduationCredits.parse("  130  "));
        assertEquals(150, GraduationCredits.parse("\t150\n"));
    }

    @Test
    public void orDefault_normalValueInRange_returnsStoredValue() {
        assertEquals(130, GraduationCredits.orDefault(130));
        assertEquals(140, GraduationCredits.orDefault(140));
    }

    @Test
    public void orDefault_minAndMaxBoundaries_returnsStoredValue() {
        assertEquals(1, GraduationCredits.orDefault(1));
        assertEquals(300, GraduationCredits.orDefault(300));
    }

    @Test
    public void orDefault_belowMin0_returnsDefault130() {
        assertEquals(130, GraduationCredits.orDefault(0));
    }

    @Test
    public void orDefault_aboveMax301_returnsDefault130() {
        assertEquals(130, GraduationCredits.orDefault(301));
    }

    @Test
    public void orDefault_negativeValue_returnsDefault130() {
        assertEquals(130, GraduationCredits.orDefault(-10));
        assertEquals(130, GraduationCredits.orDefault(Integer.MIN_VALUE));
    }

    @Test
    public void orDefault_veryLargeStoredValue_returnsDefault130() {
        assertEquals(130, GraduationCredits.orDefault(Integer.MAX_VALUE));
    }

    @Test
    public void formatTarget_defaultCredits_returnsSlashWithLeadingSpace() {
        assertEquals(" / 130", GraduationCredits.formatTarget(130));
    }

    @Test
    public void formatTarget_customCredits_returnsSlashWithLeadingSpace() {
        assertEquals(" / 140", GraduationCredits.formatTarget(140));
    }

    @Test
    public void formatTarget_minAndMaxBoundaries_returnsSlashWithLeadingSpace() {
        assertEquals(" / 1", GraduationCredits.formatTarget(1));
        assertEquals(" / 300", GraduationCredits.formatTarget(300));
    }
}
