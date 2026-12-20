package com.autobookkeeper.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Aggregated input for the monthly AI analysis, computed with SQL GROUP BY
 * queries so the service never pulls a full month of rows into memory.
 */
public record MonthlyStats(
        String month,
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        int transactionCount,
        List<Category> expenseByCategory,
        List<Merchant> topMerchants
) {

    public record Category(String category, BigDecimal amount, long count) {
    }

    public record Merchant(String merchant, long count, BigDecimal total) {
    }

    public BigDecimal balance() {
        return totalIncome.subtract(totalExpense);
    }

    public boolean empty() {
        return transactionCount == 0;
    }
}
