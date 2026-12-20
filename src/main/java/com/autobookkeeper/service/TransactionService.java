package com.autobookkeeper.service;

import com.autobookkeeper.accounting.AccountingEngine;
import com.autobookkeeper.accounting.BillImportService;
import com.autobookkeeper.api.dto.UpdateTransactionRequest;
import com.autobookkeeper.domain.Bill;
import com.autobookkeeper.domain.ProcessingStatus;
import com.autobookkeeper.domain.Transaction;
import com.autobookkeeper.domain.TransactionType;
import com.autobookkeeper.repository.TransactionRepository;
import com.autobookkeeper.security.UserTokenResolver;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
public class TransactionService {

    private static final int EXPORT_BOM = 0xFEFF;

    private final TransactionRepository transactionRepository;
    private final BillImportService billImportService;
    private final AccountingEngine accountingEngine;

    public TransactionService(TransactionRepository transactionRepository,
                              BillImportService billImportService,
                              AccountingEngine accountingEngine) {
        this.transactionRepository = transactionRepository;
        this.billImportService = billImportService;
        this.accountingEngine = accountingEngine;
    }

    public record ImportSummary(int imported, int skipped, int total) {
    }

    public record CsvExport(String label, byte[] bytes) {
    }

    public Page<Transaction> list(String ownerKey, String month, int page, int size) {
        PageRequest pageRequest = PageRequest.of(page, Math.min(size, 100));
        if (month != null && !month.isBlank()) {
            YearMonth yearMonth = parseMonth(month);
            return findPage(ownerKey, yearMonth, pageRequest);
        }
        return findPage(ownerKey, pageRequest);
    }

    public Transaction get(String ownerKey, Long id) {
        return findById(ownerKey, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));
    }

    public Transaction update(String ownerKey, Long id, UpdateTransactionRequest request) {
        Transaction transaction = get(ownerKey, id);
        transaction.update(
                request.transactionDate(),
                request.amount(),
                request.merchant(),
                TransactionType.fromLabel(request.type()),
                request.category(),
                request.status()
        );
        return transactionRepository.save(transaction);
    }

    public void delete(String ownerKey, Long id) {
        if (!existsById(ownerKey, id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found");
        }
        transactionRepository.deleteById(id);
    }

    /**
     * Imports parsed bills, skipping rows whose (date, amount, merchant) already
     * exists for the same owner.
     */
    public ImportSummary importBills(String ownerKey, byte[] data, String filename) {
        List<Bill> bills = billImportService.parse(data, filename);
        int imported = 0;
        int skipped = 0;
        for (Bill bill : bills) {
            Transaction transaction = accountingEngine.createTransaction(bill, "csv-import");
            transaction.assignOwner(ownerKey);
            boolean duplicate = transactionRepository.existsByOwnerKeyAndTransactionDateAndAmountAndMerchant(
                    transaction.getOwnerKey(),
                    transaction.getTransactionDate(),
                    transaction.getAmount(),
                    transaction.getMerchant()
            );
            if (duplicate) {
                skipped++;
                continue;
            }
            transactionRepository.save(transaction);
            imported++;
        }
        return new ImportSummary(imported, skipped, bills.size());
    }

    public CsvExport export(String ownerKey, String month) {
        YearMonth yearMonth;
        if (month != null && !month.isBlank()) {
            yearMonth = parseMonth(month);
        } else {
            yearMonth = YearMonth.now();
        }
        List<Transaction> transactions = findAll(ownerKey, yearMonth);
        StringBuilder csv = new StringBuilder();
        csv.append((char) EXPORT_BOM); // BOM for Excel Chinese support
        csv.append("日期,类型,商户,分类,金额,状态,来源,创建时间\n");
        for (Transaction tx : transactions) {
            csv.append(tx.getTransactionDate()).append(',');
            csv.append(tx.getType() == TransactionType.INCOME ? "收入" : "支出").append(',');
            csv.append(escCsv(tx.getMerchant())).append(',');
            csv.append(escCsv(tx.getCategory())).append(',');
            csv.append(tx.getAmount()).append(',');
            csv.append(tx.getStatus() == ProcessingStatus.PROCESSED ? "已处理" : tx.getStatus() == ProcessingStatus.NEEDS_REVIEW ? "需复核" : "失败").append(',');
            csv.append(escCsv(tx.getSource())).append(',');
            csv.append(tx.getCreatedAt()).append('\n');
        }
        return new CsvExport(yearMonth.toString(), csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "month must use yyyy-MM format");
        }
    }

    private String escCsv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private Page<Transaction> findPage(String ownerKey, PageRequest pageRequest) {
        if (UserTokenResolver.DEFAULT_OWNER_KEY.equals(ownerKey)) {
            return transactionRepository.findAllVisibleToDefaultOwner(pageRequest);
        }
        return transactionRepository.findAllByOwnerKeyOrderByTransactionDateDescCreatedAtDesc(ownerKey, pageRequest);
    }

    private Page<Transaction> findPage(String ownerKey, YearMonth yearMonth, PageRequest pageRequest) {
        if (UserTokenResolver.DEFAULT_OWNER_KEY.equals(ownerKey)) {
            return transactionRepository.findAllVisibleToDefaultOwnerBetween(
                    yearMonth.atDay(1),
                    yearMonth.plusMonths(1).atDay(1),
                    pageRequest
            );
        }
        return transactionRepository.findAllByOwnerKeyAndTransactionDateGreaterThanEqualAndTransactionDateLessThanOrderByTransactionDateDescCreatedAtDesc(
                ownerKey,
                yearMonth.atDay(1),
                yearMonth.plusMonths(1).atDay(1),
                pageRequest
        );
    }

    private List<Transaction> findAll(String ownerKey, YearMonth yearMonth) {
        if (UserTokenResolver.DEFAULT_OWNER_KEY.equals(ownerKey)) {
            return transactionRepository.findAllVisibleToDefaultOwnerBetween(yearMonth.atDay(1), yearMonth.plusMonths(1).atDay(1));
        }
        return transactionRepository.findAllByOwnerKeyAndTransactionDateGreaterThanEqualAndTransactionDateLessThan(ownerKey, yearMonth.atDay(1), yearMonth.plusMonths(1).atDay(1));
    }

    private java.util.Optional<Transaction> findById(Long id, String ownerKey) {
        if (UserTokenResolver.DEFAULT_OWNER_KEY.equals(ownerKey)) {
            return transactionRepository.findByIdVisibleToDefaultOwner(id);
        }
        return transactionRepository.findByIdAndOwnerKey(id, ownerKey);
    }

    private boolean existsById(Long id, String ownerKey) {
        if (UserTokenResolver.DEFAULT_OWNER_KEY.equals(ownerKey)) {
            return transactionRepository.existsByIdVisibleToDefaultOwner(id);
        }
        return transactionRepository.existsByIdAndOwnerKey(id, ownerKey);
    }

    private java.util.Optional<Transaction> findById(String ownerKey, Long id) {
        return findById(id, ownerKey);
    }

    private boolean existsById(String ownerKey, Long id) {
        return existsById(id, ownerKey);
    }
}
