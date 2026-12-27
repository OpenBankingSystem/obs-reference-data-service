package ua.obs.reference.domain;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.function.Predicate;

/** Directories without an open source, maintained by the bank. */
public enum ManagedDirectory {
    /** Worldwide BIC directory; SWIFT licenses it, so the bank loads its own copy. */
    BIC("bic", "Банки за кодами BIC", code -> code.matches("[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?")),
    NON_WORKING_DAYS("non_working_days", "Неробочі дні банку", ManagedDirectory::date),
    BUDGET_CLASSIFICATION("budget_classification", "Коди бюджетної класифікації", code -> code.matches("[0-9]{8}"));

    private final String code;
    private final String title;
    private final Predicate<String> validCode;
    ManagedDirectory(String code, String title, Predicate<String> validCode) { this.code = code; this.title = title; this.validCode = validCode; }

    public String title() { return title; }
    public boolean validCode(String entry) { return validCode.test(entry); }
    public static ManagedDirectory of(String code) {
        return Arrays.stream(values()).filter(value -> value.code.equals(code)).findFirst()
                .orElseThrow(() -> ReferenceProblem.invalid("DIRECTORY_NOT_MANAGED"));
    }
    private static boolean date(String value) {
        try { return LocalDate.parse(value).toString().equals(value); } catch (DateTimeParseException malformed) { return false; }
    }
}
