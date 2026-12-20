package com.autobookkeeper.api;

import com.autobookkeeper.domain.ProcessingStatus;
import com.autobookkeeper.domain.Transaction;
import com.autobookkeeper.domain.TransactionType;
import com.autobookkeeper.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "autobookkeeper.api-token=test-token",
        "autobookkeeper.invite-code=test-invite",
        "autobookkeeper.ai.api-key=test-key",
        "autobookkeeper.ai.endpoint=http://localhost:1/v1/chat/completions",
        "autobookkeeper.ai.max-retries=0",
        "spring.datasource.url=jdbc:h2:mem:report-integration-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class ReportAndImportTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionRepository transactionRepository;

    @BeforeEach
    void clean() {
        transactionRepository.deleteAll();
    }

    private void save(LocalDate date, String amount, String merchant, TransactionType type, String category) {
        transactionRepository.save(new Transaction(
                date, new BigDecimal(amount), merchant, type, category,
                "raw", "{}", 0.95, ProcessingStatus.PROCESSED, "test",
                Instant.parse("2026-05-10T00:00:00Z")
        ));
    }

    @Test
    void yearlyReportAggregatesMonthsCategoriesAndAverage() throws Exception {
        save(LocalDate.of(2026, 1, 10), "100.00", "超市", TransactionType.EXPENSE, "购物");
        save(LocalDate.of(2026, 2, 5), "300.00", "超市", TransactionType.EXPENSE, "购物");
        save(LocalDate.of(2026, 3, 1), "50.00", "地铁", TransactionType.EXPENSE, "交通");
        save(LocalDate.of(2026, 1, 15), "1000.00", "公司", TransactionType.INCOME, "工资");
        save(LocalDate.of(2027, 1, 1), "999.00", "明年", TransactionType.EXPENSE, "其他");

        mockMvc.perform(get("/api/transactions/yearly-report?year=2026").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(2026))
                .andExpect(jsonPath("$.totalIncome").value(1000.00))
                .andExpect(jsonPath("$.totalExpense").value(450.00))
                .andExpect(jsonPath("$.balance").value(550.00))
                .andExpect(jsonPath("$.transactionCount").value(4))
                .andExpect(jsonPath("$.avgMonthlyExpense").value(150.00))
                .andExpect(jsonPath("$.months.length()").value(12))
                .andExpect(jsonPath("$.months[0].income").value(1000.00))
                .andExpect(jsonPath("$.months[0].expense").value(100.00))
                .andExpect(jsonPath("$.months[1].expense").value(300.00))
                .andExpect(jsonPath("$.incomeByCategory[0].category").value("工资"))
                .andExpect(jsonPath("$.incomeByCategory[0].count").value(1))
                .andExpect(jsonPath("$.expenseByCategory[0].category").value("购物"))
                .andExpect(jsonPath("$.expenseByCategory[0].amount").value(400.00))
                .andExpect(jsonPath("$.expenseByCategory[0].count").value(2))
                .andExpect(jsonPath("$.expenseByCategory[1].category").value("交通"));
    }

    @Test
    void yearlyReportWithoutDataReturnsZeros() throws Exception {
        mockMvc.perform(get("/api/transactions/yearly-report?year=2024").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalExpense").value(0))
                .andExpect(jsonPath("$.avgMonthlyExpense").value(0))
                .andExpect(jsonPath("$.expenseByCategory.length()").value(0));
    }

    @Test
    void trendReturnsZeroFilledMonthsAndCurrentMonthTotals() throws Exception {
        LocalDate today = LocalDate.now();
        save(today, "20.00", "早餐店", TransactionType.EXPENSE, "餐饮");
        save(today, "500.00", "兼职", TransactionType.INCOME, "其他收入");

        mockMvc.perform(get("/api/transactions/trend?months=6").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.months.length()").value(6))
                .andExpect(jsonPath("$.months[4].income").value(0))
                .andExpect(jsonPath("$.months[5].month").value(YearMonth.now().toString()))
                .andExpect(jsonPath("$.months[5].income").value(500.00))
                .andExpect(jsonPath("$.months[5].expense").value(20.00));
    }

    @Test
    void aiAnalysisFallsBackToLocalWhenApiKeyIsPlaceholder() throws Exception {
        save(LocalDate.of(2026, 5, 1), "35.50", "早餐店", TransactionType.EXPENSE, "餐饮");
        save(LocalDate.of(2026, 5, 2), "1000.00", "公司", TransactionType.INCOME, "工资");

        mockMvc.perform(get("/api/transactions/ai-analysis?month=2026-05").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-05"))
                .andExpect(jsonPath("$.analysis").value(org.hamcrest.Matchers.containsString("财务分析报告")))
                .andExpect(jsonPath("$.analysis").value(org.hamcrest.Matchers.containsString("餐饮")));

        mockMvc.perform(get("/api/transactions/ai-analysis?month=2026-06").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analysis").value("本月暂无交易记录，无法生成分析。"));
    }

    @Test
    void aiAnalysisRejectsInvalidMonth() throws Exception {
        mockMvc.perform(get("/api/transactions/ai-analysis?month=bad").header("X-API-Token", "test-token"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void exportReturnsCsvWithBomAndRows() throws Exception {
        save(LocalDate.of(2026, 5, 1), "10.00", "早餐店,东门", TransactionType.EXPENSE, "餐饮");
        save(LocalDate.of(2026, 5, 2), "500.00", "公司", TransactionType.INCOME, "工资");

        MvcResult result = mockMvc.perform(get("/api/transactions/export?month=2026-05").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();
        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertThat(bytes[0] & 0xFF).isEqualTo(0xEF);
        assertThat(bytes[1] & 0xFF).isEqualTo(0xBB);
        assertThat(bytes[2] & 0xFF).isEqualTo(0xBF);
        String csv = new String(bytes, StandardCharsets.UTF_8);
        assertThat(csv).contains("日期,类型,商户,分类,金额,状态,来源,创建时间");
        assertThat(csv).contains("\"早餐店,东门\"");
        assertThat(csv).contains("收入");
    }

    @Test
    void exportWithoutMonthUsesCurrentMonth() throws Exception {
        save(LocalDate.now(), "9.90", "便利店", TransactionType.EXPENSE, "购物");

        MvcResult result = mockMvc.perform(get("/api/transactions/export").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8)).contains("便利店");
    }

    @Test
    void importReportsSkippedDuplicates() throws Exception {
        String csv = String.join("\n",
                "交易时间,交易对方,收/支,金额,当前状态",
                "2026-05-01 12:00:00,早餐店,支出,10.00,支付成功",
                "2026-05-02 12:00:00,地铁,支出,4.00,支付成功",
                "2026-05-03 12:00:00,公司,收入,1000.00,已收入");
        MockMultipartFile file = new MockMultipartFile("file", "bill.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/transactions/import").file(file).header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.imported").value(3))
                .andExpect(jsonPath("$.skipped").value(0))
                .andExpect(jsonPath("$.total").value(3));
        assertThat(transactionRepository.count()).isEqualTo(3);

        MockMultipartFile sameAgain = new MockMultipartFile("file", "bill.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/transactions/import").file(sameAgain).header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(0))
                .andExpect(jsonPath("$.skipped").value(3));
        assertThat(transactionRepository.count()).isEqualTo(3);

        mockMvc.perform(get("/api/transactions?month=2026-05").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void importRejectsUnparseableFile() throws Exception {
        MockMultipartFile bad = new MockMultipartFile("file", "bad.csv", "text/csv", "not a bill".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/transactions/import").file(bad).header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("error"));
    }

    @Test
    void updatesAndDeletesOwnedTransaction() throws Exception {
        Transaction saved = transactionRepository.save(new Transaction(
                LocalDate.of(2026, 5, 1), new BigDecimal("12.00"), "旧商户", TransactionType.EXPENSE, "其他",
                "raw", "{}", 0.9, ProcessingStatus.NEEDS_REVIEW, "test", Instant.now()));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/transactions/" + saved.getId())
                        .header("X-API-Token", "test-token")
                        .contentType(APPLICATION_JSON)
                        .content("{\"merchant\":\"新商户\",\"category\":\"餐饮\",\"status\":\"PROCESSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchant").value("新商户"))
                .andExpect(jsonPath("$.category").value("餐饮"))
                .andExpect(jsonPath("$.status").value("PROCESSED"));

        mockMvc.perform(get("/api/transactions/" + saved.getId()).header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchant").value("新商户"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/transactions/" + saved.getId())
                        .header("X-API-Token", "test-token"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/transactions/" + saved.getId()).header("X-API-Token", "test-token"))
                .andExpect(status().isNotFound());
    }
}
