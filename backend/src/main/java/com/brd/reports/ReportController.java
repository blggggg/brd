package com.brd.reports;

import jakarta.servlet.http.HttpServletRequest;
import com.brd.ReportGeneric;
import com.brd.walmart.ReportCover;
import com.brd.walmart.Signatures;
import com.brd.walmart.WalmartCanadaCutoff;
import com.brd.walmart.WalmartCutoffMapper;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.time.LocalDate;
import java.util.HashMap;
import com.aspose.words.Document;
import com.aspose.words.FindReplaceOptions;
import com.aspose.words.License;
import com.aspose.words.SaveFormat;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController extends ReportGeneric {
    private final ReportService reports;
    private final WalmartCutoffMapper cutoffs;
    private final WalmartCanadaCutoff cutoffPolicy = new WalmartCanadaCutoff();
    @Value("${brd.wmca.environment:LOCAL}")
    private String wmcaEnvironment;

    public ReportController(ReportService reports, WalmartCutoffMapper cutoffs) {
        this.reports = reports;
        this.cutoffs = cutoffs;
    }

    @Override
    public byte[] runTasks(long companyId, int reportFormatId, String reportNo) {
        var fields = new LinkedHashMap<String, String>();
        fields.putAll(new ReportCover().buildFields(companyId, "GENERIC_NEWARG_WMCA", reportNo));
        fields.putAll(new Signatures().buildFields());
        drawReportTable(fields);
        drawAdditionalDocuments(fields);
        return saveReport(fields);
    }

    private void drawReportTable(Map<String, String> fields) {
        fields.put("TEST_PROTOCOL", "Not available — protocol source data is not connected.");
        fields.put("OVERALL_RATING", "N/A — rating source data is not connected.");
        fields.put("COMPLIANCE_RATING", "N/A — result source data is not connected.");
        fields.put("QUALITY_RATING", "N/A — result source data is not connected.");
        fields.put("CORRECTIVE_ACTIONS", "N/A — result source data is not connected.");
        fields.put("FAILURE_SUMMARY", "No live failure data is connected.");
    }

    private void drawAdditionalDocuments(Map<String, String> fields) {
        fields.put("ADDITIONAL_DOCUMENTS", "No supporting documents are connected.");
    }

    private byte[] saveReport(Map<String, String> fields) {
        String resource = "/templates/walmart/GENERIC_NEWARG_WMCA.docx";
        try (InputStream input = getClass().getResourceAsStream(resource);
             ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (input == null) throw new IllegalStateException("Walmart template not found: " + resource);
            applyAsposeLicense();
            Document document = new Document(input);
            FindReplaceOptions options = new FindReplaceOptions();
            for (var field : fields.entrySet()) {
                document.getRange().replace("{{" + field.getKey() + "}}", field.getValue(), options);
            }
            // The supplied production-style template is the real Walmart form,
            // not a {{KEY}} placeholder template. Fill its visible report fields.
            String reportNo = fields.getOrDefault("REPORT_NO", "");
            String companyName = fields.getOrDefault("COMPANY_NAME", "Walmart Canada");
            replace(document, "<master_sample>", reportNo, options);
            replace(document, "<sample_descr>", companyName, options);
            replace(document, "Client:", "Client: " + companyName, options);
            replace(document, "Issue Date (expires in 1yr):", "Issue Date (expires in 1yr): " + LocalDate.now(), options);
            replace(document, "Overall Rating:", "Overall Rating: " + fields.get("OVERALL_RATING"), options);
            replace(document, "Compliance Rating:", "Compliance Rating: " + fields.get("COMPLIANCE_RATING"), options);
            replace(document, "Quality Rating:", "Quality Rating: " + fields.get("QUALITY_RATING"), options);
            replace(document, "Corrective Actions Report Required:", "Corrective Actions Report Required: " + fields.get("CORRECTIVE_ACTIONS"), options);
            replace(document, "Compliance Failure Details:", "Compliance Failure Details: " + fields.get("FAILURE_SUMMARY"), options);
            replace(document, "Quality Failure Details:", "Quality Failure Details: " + fields.get("FAILURE_SUMMARY"), options);
            replace(document, "Summary of Test Protocols", "Summary of Test Protocols: " + fields.get("TEST_PROTOCOL"), options);
            replace(document, "Summary of documentation provided by vendors/suppliers for the compliance evaluation",
                    "Summary of documentation provided by vendors/suppliers for the compliance evaluation: "
                            + fields.get("ADDITIONAL_DOCUMENTS"), options);
            document.save(bytes, SaveFormat.DOCX);
            return bytes.toByteArray();
        } catch (Exception error) {
            throw new IllegalStateException("Walmart report template generation failed", error);
        }
    }

    private void replace(Document document, String marker, String value, FindReplaceOptions options) throws Exception {
        if (value != null) document.getRange().replace(marker, value, options);
    }

    private void applyAsposeLicense() throws Exception {
        String licensePath = System.getenv("BRD_ASPOSE_LICENSE");
        if (licensePath == null || licensePath.isBlank()) return;
        License license = new License();
        try (InputStream licenseFile = new FileInputStream(licensePath)) {
            license.setLicense(licenseFile);
        }
    }

    @GetMapping("/generate")
    public ResponseEntity<ByteArrayResource> generateReport(@RequestParam long companyId,
                                                            @RequestParam(defaultValue = "60") int reportFormatId,
                                                            @RequestParam String reportNo,
                                                            @RequestParam(required = false) LocalDate sampleReceivedDate,
                                                            @RequestParam(defaultValue = "normal") String reportOption,
                                                            @RequestParam(defaultValue = "en") String language,
                                                            @RequestParam(defaultValue = "false") boolean zdhc,
                                                            HttpServletRequest request) {
        authorizeAndValidate(companyId, reportFormatId, reportNo, request);
        String normalizedReportNo = reportNo.trim();
        WalmartCanadaCutoff.Route route = wmcaRoute(companyId, sampleReceivedDate, reportOption, language, zdhc);
        if (route != null && route.cutoffApplies()) {
            throw new com.brd.Problem(409, "LEGACY_REPORT_ENGINE_NOT_CONFIGURED",
                    "Cutoff selected legacy format " + route.formatId() + " and cover " + route.coverId()
                            + ", but this project does not contain the legacy report engine/template and approved cover 91 data.");
        }
        boolean canada = route != null;
        byte[] docx = canada
                ? runTasks(companyId, route.formatId(), normalizedReportNo)
                : reports.generateSimulated(companyId, reportFormatId, normalizedReportNo);
        String fileName = "BRD-" + companyId + "-" + normalizedReportNo.replaceAll("[^a-zA-Z0-9._-]", "_") + ".docx";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
                .header("X-BRD-Report-Mode", canada ? "TEMPLATE" : "SIMULATED")
                .body(new ByteArrayResource(docx));
    }

    private void authorizeAndValidate(long companyId, int reportFormatId, String reportNo, HttpServletRequest request) {
        @SuppressWarnings("unchecked")
        Map<String, Object> user = (Map<String, Object>) request.getAttribute("account");
        if (user == null || "READER".equals(user.get("role"))) {
            throw new com.brd.Problem(403, "FORBIDDEN", "需要上传者或管理员权限");
        }
        if (companyId < 1 || reportFormatId < 0 || reportNo == null || reportNo.isBlank() || reportNo.length() > 100) {
            throw new com.brd.Problem(400, "INVALID_INPUT", "请提供有效的公司、报告格式和报告编号");
        }
    }

    @GetMapping("/report-plan")
    public Map<String, Object> plan(@RequestParam long companyId,
                                    @RequestParam(defaultValue = "60") int reportFormatId,
                                    @RequestParam String reportNo,
                                    @RequestParam(required = false) LocalDate sampleReceivedDate,
                                    @RequestParam(defaultValue = "normal") String reportOption,
                                    @RequestParam(defaultValue = "en") String language,
                                    @RequestParam(defaultValue = "false") boolean zdhc,
                                    HttpServletRequest request) {
        @SuppressWarnings("unchecked")
        Map<String, Object> user = (Map<String, Object>) request.getAttribute("account");
        if (user == null || "READER".equals(user.get("role"))) {
            throw new com.brd.Problem(403, "FORBIDDEN", "需要上传者或管理员权限");
        }
        if (companyId < 1 || reportFormatId < 0 || reportNo.isBlank() || reportNo.length() > 100) {
            throw new com.brd.Problem(400, "INVALID_INPUT", "请提供有效的公司、报告格式和报告编号");
        }
        WalmartCanadaCutoff.Route route = wmcaRoute(companyId, sampleReceivedDate, reportOption, language, zdhc);
        int selectedFormat = route == null ? reportFormatId : route.formatId();
        Map<String, Object> plan = new HashMap<>(reports.plan(companyId, selectedFormat, reportNo.trim()));
        if (route != null) {
            plan.put("requestedReportFormatId", reportFormatId);
            plan.put("selectedReportFormatId", route.formatId());
            plan.put("selectedCoverId", route.coverId());
            plan.put("selectedTemplate", route.template());
            plan.put("cutoffApplied", route.cutoffApplies());
            plan.put("cutoffEnvironment", wmcaEnvironment);
            plan.put("sampleReceivedDate", sampleReceivedDate == null ? "" : sampleReceivedDate.toString());
        }
        return plan;
    }

    private WalmartCanadaCutoff.Route wmcaRoute(long companyId, LocalDate sampleReceivedDate,
                                                  String reportOption, String language, boolean zdhc) {
        if (companyId != WalmartCanadaCutoff.WAL_CAN && companyId != WalmartCanadaCutoff.CANADA_SOFTLINES) return null;
        LocalDate cutoff = cutoffs.approvedCutoff(wmcaEnvironment, companyId);
        boolean cutoffScope = "normal".equalsIgnoreCase(reportOption == null ? "" : reportOption.trim())
                && "en".equalsIgnoreCase(language == null ? "" : language.trim()) && !zdhc;
        if (cutoff != null && cutoffScope && sampleReceivedDate == null) {
            throw new com.brd.Problem(400, "SAMPLE_RECEIVED_DATE_REQUIRED",
                    "已配置 WMCA cutoff；必须提供 sampleReceivedDate 才能在加载任务前选择新旧格式。");
        }
        LocalDate walCanCutoff = companyId == WalmartCanadaCutoff.WAL_CAN ? cutoff : null;
        LocalDate softlinesCutoff = companyId == WalmartCanadaCutoff.CANADA_SOFTLINES ? cutoff : null;
        return cutoffPolicy.select(new WalmartCanadaCutoff.Request(companyId, sampleReceivedDate,
                reportOption, language, zdhc), walCanCutoff, softlinesCutoff);
    }

    @PostMapping("/self-test/seed")
    @Transactional
    public Map<String, Object> seed(HttpServletRequest request) {
        @SuppressWarnings("unchecked")
        Map<String, Object> user = (Map<String, Object>) request.getAttribute("account");
        if (user == null || !"ADMIN".equals(user.get("role"))) {
            throw new com.brd.Problem(403, "FORBIDDEN", "需要管理员权限");
        }
        return reports.seedSelfTestTasks();
    }

    @GetMapping("/self-test/generate")
    public ResponseEntity<ByteArrayResource> generate(@RequestParam long companyId,
                                                       @RequestParam(defaultValue = "60") int reportFormatId,
                                                       @RequestParam String reportNo,
                                                       HttpServletRequest request) {
        @SuppressWarnings("unchecked")
        Map<String, Object> user = (Map<String, Object>) request.getAttribute("account");
        if (user == null || "READER".equals(user.get("role"))) {
            throw new com.brd.Problem(403, "FORBIDDEN", "需要上传者或管理员权限");
        }
        if (companyId < 1 || reportFormatId < 0 || reportNo.isBlank() || reportNo.length() > 100) {
            throw new com.brd.Problem(400, "INVALID_INPUT", "请提供有效的公司、报告格式和报告编号");
        }
        byte[] docx = companyId == 2105259L ? runTasks(companyId, reportFormatId, reportNo.trim())
                : reports.generateSimulated(companyId, reportFormatId, reportNo.trim());
        String fileName = "BRD-" + companyId + "-" + reportNo.trim().replaceAll("[^a-zA-Z0-9._-]", "_") + ".docx";
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
                .header("X-BRD-Report-Mode", companyId == 2105259L ? "TEMPLATE" : "SIMULATED")
                .body(new ByteArrayResource(docx));
    }
}
