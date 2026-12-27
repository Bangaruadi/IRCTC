package com.an.cob.ms.rail.util;

/**
 * Generates and validates 10-digit Indian Railways style PNR numbers
 * where the 10th digit is a Luhn check digit (prevents single-digit typos on lookup).
 */
public final class PnrLuhnUtil {

    private PnrLuhnUtil() {
    }

    /**
     * Builds a 10-digit PNR from a positive 9-digit base number by appending the Luhn check digit.
     */
    public static String fromNineDigitBase(long nineDigitBase) {
        if (nineDigitBase < 100_000_000L || nineDigitBase > 999_999_999L) {
            throw new IllegalArgumentException("PNR base must be a 9-digit number between 100000000 and 999999999");
        }
        String base = Long.toString(nineDigitBase);
        int checkDigit = computeCheckDigit(base);
        return base + checkDigit;
    }

    /**
     * Computes the Luhn check digit for a numeric prefix (so prefix + checkDigit passes Luhn validation).
     */
    public static int computeCheckDigit(String numericPrefix) {
        int sum = 0;
        boolean doubleDigit = true; // rightmost digit of prefix is immediately left of the check digit
        for (int i = numericPrefix.length() - 1; i >= 0; i--) {
            int digit = numericPrefix.charAt(i) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return (10 - (sum % 10)) % 10;
    }

    /**
     * Validates that a PNR is exactly 10 digits and satisfies the Luhn checksum.
     */
    public static boolean isValid(String pnr) {
        if (pnr == null || !pnr.matches("\\d{10}")) {
            return false;
        }
        int sum = 0;
        boolean doubleDigit = false;
        for (int i = pnr.length() - 1; i >= 0; i--) {
            int digit = pnr.charAt(i) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }
}
