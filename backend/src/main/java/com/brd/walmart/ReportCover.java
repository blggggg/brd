package com.brd.walmart;

import java.util.Map;

public class ReportCover {
    public Map<String, String> buildFields(long companyId, String templateName, String reportNo) {
        String companyName = companyId == WalmartCanadaCutoff.CANADA_SOFTLINES
                ? "Canada Softlines" : "Walmart Canada";
        return Map.of(
                "COMPANY_ID", Long.toString(companyId),
                "COMPANY_NAME", companyName,
                "TEMPLATE_NAME", templateName,
                "REPORT_NO", reportNo,
                "MASTER_SAMPLE_NO", reportNo
        );
    }
}
