package com.autobookkeeper.api;

import com.autobookkeeper.api.dto.MonthlySummaryResponse;
import com.autobookkeeper.api.dto.TransactionResponse;
import com.autobookkeeper.api.dto.TrendResponse;
import com.autobookkeeper.api.dto.UpdateTransactionRequest;
import com.autobookkeeper.api.dto.YearlyReportResponse;
import com.autobookkeeper.security.AuthenticatedUser;
import com.autobookkeeper.service.ReportService;
import com.autobookkeeper.service.TransactionService;
import com.autobookkeeper.service.TransactionService.CsvExport;
import com.autobookkeeper.service.TransactionService.ImportSummary;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;
    private final ReportService reportService;

    public TransactionController(TransactionService transactionService, ReportService reportService) {
        this.transactionService = transactionService;
        this.reportService = reportService;
    }

    @GetMapping
    public Page<TransactionResponse> list(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          @RequestParam(required = false) String month,
                                          HttpServletRequest request) {
        return transactionService.list(ownerKey(request), month, page, size).map(TransactionResponse::from);
    }

    @GetMapping("/summary")
    public MonthlySummaryResponse summary(@RequestParam String month, HttpServletRequest request) {
        return reportService.monthlySummary(ownerKey(request), month);
    }

    @GetMapping("/trend")
    public TrendResponse trend(@RequestParam(defaultValue = "6") int months, HttpServletRequest request) {
        return reportService.trend(ownerKey(request), months);
    }

    @GetMapping("/yearly-report")
    public YearlyReportResponse yearlyReport(@RequestParam(defaultValue = "2026") int year, HttpServletRequest request) {
        return reportService.yearlyReport(ownerKey(request), year);
    }

    @GetMapping("/ai-analysis")
    public Map<String, String> aiAnalysis(@RequestParam String month, HttpServletRequest request) {
        String analysis = reportService.aiAnalysis(ownerKey(request), month);
        return Map.of("month", month, "analysis", analysis);
    }

    @PostMapping("/import")
    public Map<String, Object> importBills(@RequestParam("file") MultipartFile file, HttpServletRequest request) {
        try {
            ImportSummary summary = transactionService.importBills(ownerKey(request), file.getBytes(), file.getOriginalFilename());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "ok");
            result.put("imported", summary.imported());
            result.put("skipped", summary.skipped());
            result.put("total", summary.total());
            return result;
        } catch (IllegalArgumentException e) {
            return Map.of("status", "error", "message", e.getMessage());
        } catch (Exception e) {
            return Map.of("status", "error", "message", "文件解析失败: " + e.getMessage());
        }
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String month, HttpServletRequest request) {
        CsvExport export = transactionService.export(ownerKey(request), month);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
        headers.setContentDispositionFormData("attachment", "autobookkeeper-" + export.label() + ".csv");
        return ResponseEntity.ok().headers(headers).body(export.bytes());
    }

    @GetMapping("/{id}")
    public TransactionResponse get(@PathVariable Long id, HttpServletRequest request) {
        return TransactionResponse.from(transactionService.get(ownerKey(request), id));
    }

    @PatchMapping("/{id}")
    public TransactionResponse update(@PathVariable Long id,
                                      @RequestBody UpdateTransactionRequest request,
                                      HttpServletRequest httpRequest) {
        return TransactionResponse.from(transactionService.update(ownerKey(httpRequest), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        transactionService.delete(ownerKey(request), id);
        return ResponseEntity.noContent().build();
    }

    private String ownerKey(HttpServletRequest request) {
        return AuthenticatedUser.fromRequest(request).ownerKey();
    }
}
