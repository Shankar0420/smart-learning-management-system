package com.lms.util;

import com.lms.exception.BadRequestException;

import java.util.regex.Pattern;

/**
 * Normalization and strict validation helpers for 10-digit Indian mobile numbers.
 */
public final class MobileNumberUtils {

    private static final Pattern TEN_DIGITS_PATTERN = Pattern.compile("^\\d{10}$");
    private static final Pattern ALL_ZEROS_PATTERN = Pattern.compile("^0{10}$");

    private MobileNumberUtils() {
    }

    /**
     * Normalizes an input mobile number (stripping spaces/dashes and optional +91/0 prefix when 11-12 digits)
     * and validates that the result contains exactly 10 digits with no letters or invalid characters.
     */
    public static String normalizeAndValidate(String rawMobile) {
        if (rawMobile == null || rawMobile.isBlank()) {
            throw new BadRequestException("Mobile number is required and must contain exactly 10 digits.");
        }

        String cleaned = rawMobile.trim().replaceAll("[\\s\\-()]", "");
        if (cleaned.startsWith("+91")) {
            cleaned = cleaned.substring(3);
        } else if (cleaned.length() == 12 && cleaned.startsWith("91")) {
            cleaned = cleaned.substring(2);
        } else if (cleaned.length() == 11 && cleaned.startsWith("0")) {
            cleaned = cleaned.substring(1);
        }

        if (!TEN_DIGITS_PATTERN.matcher(cleaned).matches() || ALL_ZEROS_PATTERN.matcher(cleaned).matches()) {
            throw new BadRequestException("Mobile number must be a valid 10-digit numeric Indian mobile number.");
        }

        return cleaned;
    }

    /**
     * Normalizes without throwing if input looks like a mobile number; returns trimmed original otherwise.
     */
    public static String normalizeBestEffort(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.contains("@")) {
            return trimmed.toLowerCase();
        }
        String cleaned = trimmed.replaceAll("[\\s\\-()]", "");
        if (cleaned.startsWith("+91")) {
            cleaned = cleaned.substring(3);
        } else if (cleaned.length() == 12 && cleaned.startsWith("91")) {
            cleaned = cleaned.substring(2);
        } else if (cleaned.length() == 11 && cleaned.startsWith("0")) {
            cleaned = cleaned.substring(1);
        }
        return cleaned;
    }

    public static boolean isValidTenDigitMobile(String value) {
        return value != null
                && TEN_DIGITS_PATTERN.matcher(value).matches()
                && !ALL_ZEROS_PATTERN.matcher(value).matches();
    }

    /**
     * Trims email input and returns null if blank so optional emails never collide on DB UNIQUE indexes.
     */
    public static String normalizeOptionalEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase();
    }
}
