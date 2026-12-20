package com.autobookkeeper.service;

import com.autobookkeeper.accounting.AccountingEngine;
import com.autobookkeeper.ai.AIService;
import com.autobookkeeper.domain.Bill;
import com.autobookkeeper.domain.Transaction;
import com.autobookkeeper.repository.TransactionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Screenshot processing pipeline with content-hash idempotency: submitting the
 * same screenshot twice for the same owner returns the existing transaction
 * instead of calling the vision model again.
 */
@Service
public class ProcessService {

    private final AIService aiService;
    private final AccountingEngine accountingEngine;
    private final TransactionRepository transactionRepository;

    public ProcessService(AIService aiService, AccountingEngine accountingEngine, TransactionRepository transactionRepository) {
        this.aiService = aiService;
        this.accountingEngine = accountingEngine;
        this.transactionRepository = transactionRepository;
    }

    public Transaction process(byte[] imageData, String ownerKey, String source) {
        String owner = normalizeOwner(ownerKey);
        String hash = sha256Hex(imageData);
        Transaction existing = transactionRepository.findByOwnerKeyAndImageHash(owner, hash).orElse(null);
        if (existing != null) {
            return existing;
        }
        Bill bill = aiService.extractBillFromImage(imageData);
        Transaction transaction = accountingEngine.createTransaction(bill, source);
        transaction.assignOwner(owner);
        transaction.attachImageHash(hash);
        try {
            return transactionRepository.saveAndFlush(transaction);
        } catch (DataIntegrityViolationException exception) {
            // A concurrent request stored the same screenshot first.
            return transactionRepository.findByOwnerKeyAndImageHash(owner, hash).orElseThrow(() -> exception);
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private String normalizeOwner(String ownerKey) {
        return ownerKey == null || ownerKey.isBlank() ? "default" : ownerKey;
    }
}
