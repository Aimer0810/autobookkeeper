package com.autobookkeeper.service;

import com.autobookkeeper.ai.AIAnalysisService;
import com.autobookkeeper.api.dto.MonthlySummaryResponse;
import com.autobookkeeper.api.dto.TrendResponse;
import com.autobookkeeper.api.dto.YearlyReportResponse;
import com.autobookkeeper.domain.TransactionType;
import com.autobookkeeper.repository.TransactionRepository;
import com.autobookkeeper.repository.TransactionRepository.CategoryTotalProjection;
import com.autobookkeeper.security.UserTokenResolver;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reporting and aggregation. Every statistic is pushed down to SQL GROUP BY
 * queries; only the small aggregated result sets are processed in Java.
 */
@Service
public class ReportService {

    private final TransactionRepository transactionRepository;
    private final AIAnalysisService aiAnalysisService;

    public ReportService(TransactionRepository transactionRepository, AIAnalysisService aiAnalysisService) {
        this.transactionRepository = transactionRepository;
        this.aiAnalysisService = aiAnalysisService;
    }

    public static YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "month must use yyyy-MM format");
        }
    }

    public MonthlySummaryResponse monthlySummary(String ownerKey, String month) {
        YearMonth yearMonth = parseMonth(month);
        List<CategoryTotalProjection> rows = categoryTotals(ownerKey, yearMonth.atDay(1), yearMonth.plusMonths(1).atDay(1));
        BigDecimal incomeTotal = BigDecimal.ZERO;
        BigDecimal expenseTotal = BigDecimal.ZERO;
        List<MonthlySummaryResponse.CategorySummary> incomeCategories = new ArrayList<>();
        List<MonthlySummaryResponse.CategorySummary> expenseCategories = new ArrayList<>();
        for (CategoryTotalProjection row : rows) {
            if (typeOf(row) == TransactionType.INCOME) {
                incomeTotal = incomeTotal.add(totalOf(row));
                incomeCategories.add(new MonthlySummaryResponse.CategorySummary(row.getCategory(), totalOf(row)));
            } else {
                expenseTotal = expenseTotal.add(totalOf(row));
                expenseCategories.add(new MonthlySummaryResponse.CategorySummary(row.getCategory(), totalOf(row)));
            }
        }
        return new MonthlySummaryResponse(
                month,
                incomeTotal,
                expenseTotal,
                incomeTotal.subtract(expenseTotal),
                incomeCategories,
                expenseCategories
        );
    }

    public TrendResponse trend(String ownerKey, int months) {
        int safeMonths = Math.max(1, months);
        YearMonth end = YearMonth.now();
        YearMonth start = end.minusMonths(safeMonths - 1);
        LocalDate startDate = start.atDay(1);
        LocalDate endDate = end.plusMonths(1).atDay(1);
        List<Object[]> rows = isDefaultOwner(ownerKey)
                ? transactionRepository.aggregateMonthlyByTypeVisibleToDefaultOwner(startDate, endDate)
                : transactionRepository.aggregateMonthlyByType(ownerKey, startDate, endDate);

        Map<String, BigDecimal[]> monthlyData = new LinkedHashMap<>();
        for (int i = 0; i < safeMonths; i++) {
            monthlyData.put(start.plusMonths(i).toString(), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (Object[] row : rows) {
            String key = YearMonth.of(toInt(row[0]), toInt(row[1])).toString();
            BigDecimal[] totals = monthlyData.get(key);
            if (totals == null) {
                continue;
            }
            if ("INCOME".equalsIgnoreCase(String.valueOf(row[2]))) {
                totals[0] = totals[0].add(toBigDecimal(row[3]));
            } else {
                totals[1] = totals[1].add(toBigDecimal(row[3]));
            }
        }
        List<TrendResponse.MonthData> result = new ArrayList<>();
        for (Map.Entry<String, BigDecimal[]> entry : monthlyData.entrySet()) {
            result.add(new TrendResponse.MonthData(entry.getKey(), entry.getValue()[0], entry.getValue()[1]));
        }
        return new TrendResponse(result);
    }

    public YearlyReportResponse yearlyReport(String ownerKey, int year) {
        LocalDate startDate = LocalDate.of(year, 1, 1);
        LocalDate endDate = LocalDate.of(year + 1, 1, 1);
        List<Object[]> rows = isDefaultOwner(ownerKey)
                ? transactionRepository.aggregateYearlyVisibleToDefaultOwner(startDate, endDate)
                : transactionRepository.aggregateYearly(ownerKey, startDate, endDate);

        Map<String, BigDecimal[]> monthly = new LinkedHashMap<>();
        for (int m = 1; m <= 12; m++) {
            monthly.put(String.format("%d-%02d", year, m), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        Map<String, BigDecimal[]> incomeCat = new LinkedHashMap<>();
        Map<String, BigDecimal[]> expenseCat = new LinkedHashMap<>();
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalExpense = BigDecimal.ZERO;
        int transactionCount = 0;

        for (Object[] row : rows) {
            int month = toInt(row[1]);
            boolean income = "INCOME".equalsIgnoreCase(String.valueOf(row[2]));
            String category = String.valueOf(row[3]);
            BigDecimal total = toBigDecimal(row[4]);
            long count = toLong(row[5]);
            transactionCount += (int) count;

            BigDecimal[] monthTotals = monthly.get(String.format("%d-%02d", year, month));
            if (monthTotals != null) {
                if (income) {
                    monthTotals[0] = monthTotals[0].add(total);
                } else {
                    monthTotals[1] = monthTotals[1].add(total);
                }
            }
            if (income) {
                totalIncome = totalIncome.add(total);
                accumulate(incomeCat, category, total, count);
            } else {
                totalExpense = totalExpense.add(total);
                accumulate(expenseCat, category, total, count);
            }
        }

        List<YearlyReportResponse.MonthData> monthList = new ArrayList<>();
        for (Map.Entry<String, BigDecimal[]> entry : monthly.entrySet()) {
            monthList.add(new YearlyReportResponse.MonthData(entry.getKey(), entry.getValue()[0], entry.getValue()[1]));
        }
        long monthsWithExpense = monthly.values().stream().filter(v -> v[1].compareTo(BigDecimal.ZERO) > 0).count();
        BigDecimal avgMonthly = monthsWithExpense > 0
                ? totalExpense.divide(BigDecimal.valueOf(monthsWithExpense), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        return new YearlyReportResponse(
                year,
                totalIncome,
                totalExpense,
                totalIncome.subtract(totalExpense),
                monthList,
                toCategoryData(incomeCat),
                toCategoryData(expenseCat),
                transactionCount,
                avgMonthly
        );
    }

    public String aiAnalysis(String ownerKey, String month) {
        YearMonth yearMonth = parseMonth(month);
        return aiAnalysisService.analyze(month, monthlyStats(ownerKey, yearMonth));
    }

    public MonthlyStats monthlyStats(String ownerKey, YearMonth yearMonth) {
        LocalDate startDate = yearMonth.atDay(1);
        LocalDate endDate = yearMonth.plusMonths(1).atDay(1);
        List<CategoryTotalProjection> rows = categoryTotals(ownerKey, startDate, endDate);
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        int count = 0;
        List<MonthlyStats.Category> expenseCategories = new ArrayList<>();
        for (CategoryTotalProjection row : rows) {
            count += (int) row.getCnt();
            if (typeOf(row) == TransactionType.INCOME) {
                income = income.add(totalOf(row));
            } else {
                expense = expense.add(totalOf(row));
                expenseCategories.add(new MonthlyStats.Category(row.getCategory(), totalOf(row), row.getCnt()));
            }
        }
        expenseCategories.sort(Comparator.comparing(MonthlyStats.Category::amount).reversed());

        List<Object[]> merchantRows = isDefaultOwner(ownerKey)
                ? transactionRepository.findTopExpenseMerchantsVisibleToDefaultOwner(startDate, endDate)
                : transactionRepository.findTopExpenseMerchants(ownerKey, startDate, endDate);
        List<MonthlyStats.Merchant> merchants = new ArrayList<>();
        for (Object[] row : merchantRows) {
            merchants.add(new MonthlyStats.Merchant(String.valueOf(row[0]), toLong(row[1]), toBigDecimal(row[2])));
        }
        return new MonthlyStats(yearMonth.toString(), income, expense, count, expenseCategories, merchants);
    }

    private List<CategoryTotalProjection> categoryTotals(String ownerKey, LocalDate startDate, LocalDate endDate) {
        List<CategoryTotalProjection> rows = isDefaultOwner(ownerKey)
                ? new ArrayList<>(transactionRepository.aggregateVisibleToDefaultOwner(startDate, endDate))
                : new ArrayList<>(transactionRepository.aggregateByCategoryAndType(ownerKey, startDate, endDate));
        // Preserve the historical ordering: categories follow the first occurrence in (date, createdAt) order.
        rows.sort(Comparator.comparing(CategoryTotalProjection::getMinDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(CategoryTotalProjection::getMinCreated, Comparator.nullsLast(Comparator.<Instant>naturalOrder())));
        return rows;
    }

    private void accumulate(Map<String, BigDecimal[]> target, String category, BigDecimal total, long count) {
        BigDecimal[] values = target.computeIfAbsent(category, key -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        values[0] = values[0].add(total);
        values[1] = values[1].add(BigDecimal.valueOf(count));
    }

    private List<YearlyReportResponse.CategoryData> toCategoryData(Map<String, BigDecimal[]> categories) {
        return categories.entrySet().stream()
                .sorted((a, b) -> b.getValue()[0].compareTo(a.getValue()[0]))
                .map(entry -> new YearlyReportResponse.CategoryData(entry.getKey(), entry.getValue()[0], entry.getValue()[1].intValue()))
                .toList();
    }

    private boolean isDefaultOwner(String ownerKey) {
        return UserTokenResolver.DEFAULT_OWNER_KEY.equals(ownerKey);
    }

    private TransactionType typeOf(CategoryTotalProjection row) {
        return row.getType() == null ? TransactionType.EXPENSE : row.getType();
    }

    private BigDecimal totalOf(CategoryTotalProjection row) {
        return row.getTotal() == null ? BigDecimal.ZERO : row.getTotal();
    }

    private static int toInt(Object value) {
        return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
    }

    private static long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return new BigDecimal(value.toString());
    }
}
