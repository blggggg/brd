package com.brd.walmart;

import java.time.LocalDate;
import java.util.Locale;

/** Sample-received-date routing rules described in BRD-000003 V8. */
public final class WalmartCanadaCutoff {
    public static final long WAL_CAN = 2_105_259L;
    public static final long CANADA_SOFTLINES = 2_330_729L;

    public record Request(long companyId, LocalDate sampleReceivedDate, String reportOption,
                          String language, boolean zdhc) {}
    public record Route(boolean cutoffApplies, int formatId, int coverId, String template) {}

    /** Null cutoff means the new format remains selected; it never silently routes to legacy. */
    public Route select(Request request, LocalDate walCanCutoff, LocalDate softlinesCutoff) {
        if (request == null) throw new IllegalArgumentException("request is required");
        int legacyFormat = switch ((int) request.companyId()) {
            case (int) WAL_CAN -> 20;
            case (int) CANADA_SOFTLINES -> 3;
            default -> -1;
        };
        if (legacyFormat < 0) return new Route(false, -1, -1, "");

        LocalDate cutoff = request.companyId() == WAL_CAN ? walCanCutoff : softlinesCutoff;
        boolean eligible = cutoff != null
                && request.sampleReceivedDate() != null
                && request.sampleReceivedDate().isBefore(cutoff)
                && "normal".equalsIgnoreCase(trim(request.reportOption()))
                && "en".equalsIgnoreCase(trim(request.language()))
                && !request.zdhc();

        if (eligible) {
            String oldTemplate = request.companyId() == WAL_CAN
                    ? "GENERIC_NEWARG_WM.dot" : "GENERIC_NEWARG.dot";
            return new Route(true, legacyFormat, 91, oldTemplate);
        }
        return new Route(false, 60, 0, "GENERIC_NEWARG_WMCA.dot");
    }

    private static String trim(String value) { return value == null ? "" : value.trim(); }
}
