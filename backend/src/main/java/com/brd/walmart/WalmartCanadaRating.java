package com.brd.walmart;

import java.util.*;

/** Implements Walmart Canada rating and corrective-action rules from BRD-000003 V4. */
public final class WalmartCanadaRating {
    private static final Set<String> CORRECTIVE_EXCLUSIONS = Set.of("WM0174", "WM0175", "WM0176", "WM0177");
    private static final List<String> DEFAULT_PRIORITY = List.of(
            "FAIL", "MARGINAL PASS", "PASS", "DATA", "NA", "N/A", "NOT APPLICABLE");

    public record TestResult(String testLineId, String failCode, String rating, boolean mapped) {}
    public record Result(String complianceRating, String qualityRating,
                         String correctiveActionsRequired, List<TestResult> complianceFailures,
                         List<TestResult> qualityFailures) {}

    private final List<String> ratingPriority;
    private final String noTestRating;

    public WalmartCanadaRating() { this(DEFAULT_PRIORITY, "N/A"); }

    public WalmartCanadaRating(List<String> ratingPriority, String noTestRating) {
        this.ratingPriority = ratingPriority.stream().map(WalmartCanadaRating::normalizeRating).toList();
        this.noTestRating = normalizeRating(noTestRating);
    }

    public Result evaluate(String overallRating, List<TestResult> source) {
        List<TestResult> tests = source == null ? List.of() : source.stream()
                .filter(Objects::nonNull).filter(TestResult::mapped).toList();
        List<TestResult> compliance = tests.stream().filter(t -> !isQualityCode(t.failCode())).toList();
        List<TestResult> quality = tests.stream().filter(t -> isQualityCode(t.failCode())).toList();

        String complianceRating = aggregate(compliance);
        String qualityRating = aggregate(quality);
        String corrective = correctiveAction(overallRating, tests);

        return new Result(complianceRating, qualityRating, corrective,
                failures(compliance), failures(quality));
    }

    private String aggregate(List<TestResult> tests) {
        if (tests.isEmpty()) return noTestRating;
        if (tests.stream().anyMatch(t -> blank(t.testLineId()) || blank(t.rating()))) return "";
        List<String> ratings = tests.stream().map(t -> normalizeRating(t.rating())).toList();
        for (String priority : ratingPriority) if (ratings.contains(priority)) return priority;
        return "";
    }

    private String correctiveAction(String overall, List<TestResult> tests) {
        if (blank(overall)) return "";
        if (tests.stream().anyMatch(t -> blank(t.testLineId()))) return "";
        List<TestResult> applicable = tests.stream()
                .filter(t -> !hasCorrectiveExclusion(t.testLineId(), tests)).toList();
        if (applicable.stream().anyMatch(t -> blank(t.rating()))) return "";
        boolean failed = applicable.stream().anyMatch(t -> "FAIL".equals(normalizeRating(t.rating())));
        return "FAIL".equals(normalizeRating(overall)) && failed ? "Yes" : "No";
    }

    private boolean hasCorrectiveExclusion(String testLineId, List<TestResult> tests) {
        return tests.stream().filter(t -> Objects.equals(testLineId, t.testLineId()))
                .map(TestResult::failCode).map(WalmartCanadaRating::normalizeCode)
                .anyMatch(CORRECTIVE_EXCLUSIONS::contains);
    }

    private List<TestResult> failures(List<TestResult> tests) {
        return tests.stream().filter(t -> "FAIL".equals(normalizeRating(t.rating()))).toList();
    }

    private static boolean isQualityCode(String code) { return normalizeCode(code).startsWith("WM"); }
    private static String normalizeCode(String value) { return value == null ? "" : value.trim().toUpperCase(Locale.ROOT); }
    private static String normalizeRating(String value) { return value == null ? "" : value.trim().toUpperCase(Locale.ROOT); }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
}
