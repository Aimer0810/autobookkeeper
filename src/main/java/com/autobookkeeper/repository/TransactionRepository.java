package com.autobookkeeper.repository;

import com.autobookkeeper.domain.Transaction;
import com.autobookkeeper.domain.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Page<Transaction> findAllByOrderByTransactionDateDescCreatedAtDesc(Pageable pageable);

    Page<Transaction> findAllByOwnerKeyOrderByTransactionDateDescCreatedAtDesc(String ownerKey, Pageable pageable);

    @Query("""
            select transaction from Transaction transaction
            where transaction.ownerKey = 'default' or transaction.ownerKey is null
            order by transaction.transactionDate desc, transaction.createdAt desc
            """)
    Page<Transaction> findAllVisibleToDefaultOwner(Pageable pageable);

    Page<Transaction> findAllByTransactionDateGreaterThanEqualAndTransactionDateLessThanOrderByTransactionDateDescCreatedAtDesc(LocalDate startDate, LocalDate endDate, Pageable pageable);

    Page<Transaction> findAllByOwnerKeyAndTransactionDateGreaterThanEqualAndTransactionDateLessThanOrderByTransactionDateDescCreatedAtDesc(String ownerKey, LocalDate startDate, LocalDate endDate, Pageable pageable);

    @Query("""
            select transaction from Transaction transaction
            where (transaction.ownerKey = 'default' or transaction.ownerKey is null)
              and transaction.transactionDate >= :startDate
              and transaction.transactionDate < :endDate
            order by transaction.transactionDate desc, transaction.createdAt desc
            """)
    Page<Transaction> findAllVisibleToDefaultOwnerBetween(LocalDate startDate, LocalDate endDate, Pageable pageable);

    List<Transaction> findAllByTransactionDateGreaterThanEqualAndTransactionDateLessThan(LocalDate startDate, LocalDate endDate);

    List<Transaction> findAllByOwnerKeyAndTransactionDateGreaterThanEqualAndTransactionDateLessThan(String ownerKey, LocalDate startDate, LocalDate endDate);

    @Query("""
            select transaction from Transaction transaction
            where (transaction.ownerKey = 'default' or transaction.ownerKey is null)
              and transaction.transactionDate >= :startDate
              and transaction.transactionDate < :endDate
            """)
    List<Transaction> findAllVisibleToDefaultOwnerBetween(LocalDate startDate, LocalDate endDate);

    Optional<Transaction> findByIdAndOwnerKey(Long id, String ownerKey);

    @Query("""
            select transaction from Transaction transaction
            where transaction.id = :id
              and (transaction.ownerKey = 'default' or transaction.ownerKey is null)
            """)
    Optional<Transaction> findByIdVisibleToDefaultOwner(Long id);

    boolean existsByIdAndOwnerKey(Long id, String ownerKey);

    @Query("""
            select count(transaction) > 0 from Transaction transaction
            where transaction.id = :id
              and (transaction.ownerKey = 'default' or transaction.ownerKey is null)
            """)
    boolean existsByIdVisibleToDefaultOwner(Long id);

    @Modifying
    @Query("""
            update Transaction transaction
            set transaction.ownerKey = :ownerKey
            where transaction.ownerKey = 'default' or transaction.ownerKey is null
            """)
    int migrateLegacyTransactionsToOwner(@Param("ownerKey") String ownerKey);

    // ---- Stage 3: aggregation pushed down to SQL ----

    interface CategoryTotalProjection {
        String getCategory();

        TransactionType getType();

        BigDecimal getTotal();

        long getCnt();

        LocalDate getMinDate();

        Instant getMinCreated();
    }

    @Query("""
            select t.category as category, t.type as type, sum(t.amount) as total, count(t) as cnt,
                   min(t.transactionDate) as minDate, min(t.createdAt) as minCreated
            from Transaction t
            where t.ownerKey = :ownerKey
              and t.transactionDate >= :startDate
              and t.transactionDate < :endDate
            group by t.category, t.type
            """)
    List<CategoryTotalProjection> aggregateByCategoryAndType(@Param("ownerKey") String ownerKey,
                                                             @Param("startDate") LocalDate startDate,
                                                             @Param("endDate") LocalDate endDate);

    @Query("""
            select t.category as category, t.type as type, sum(t.amount) as total, count(t) as cnt,
                   min(t.transactionDate) as minDate, min(t.createdAt) as minCreated
            from Transaction t
            where (t.ownerKey = 'default' or t.ownerKey is null)
              and t.transactionDate >= :startDate
              and t.transactionDate < :endDate
            group by t.category, t.type
            """)
    List<CategoryTotalProjection> aggregateVisibleToDefaultOwner(@Param("startDate") LocalDate startDate,
                                                                 @Param("endDate") LocalDate endDate);

    @Query(value = """
            SELECT x.yr AS yr, x.mo AS mo, x.tx_type AS tx_type, SUM(x.amount) AS total
            FROM (
                SELECT CAST(EXTRACT(YEAR FROM t.transaction_date) AS INTEGER) AS yr,
                       CAST(EXTRACT(MONTH FROM t.transaction_date) AS INTEGER) AS mo,
                       t.type AS tx_type,
                       t.amount AS amount
                FROM transactions t
                WHERE t.owner_key = :ownerKey
                  AND t.transaction_date >= :startDate AND t.transaction_date < :endDate
            ) x
            GROUP BY x.yr, x.mo, x.tx_type
            """, nativeQuery = true)
    List<Object[]> aggregateMonthlyByType(@Param("ownerKey") String ownerKey,
                                          @Param("startDate") LocalDate startDate,
                                          @Param("endDate") LocalDate endDate);

    @Query(value = """
            SELECT x.yr AS yr, x.mo AS mo, x.tx_type AS tx_type, SUM(x.amount) AS total
            FROM (
                SELECT CAST(EXTRACT(YEAR FROM t.transaction_date) AS INTEGER) AS yr,
                       CAST(EXTRACT(MONTH FROM t.transaction_date) AS INTEGER) AS mo,
                       t.type AS tx_type,
                       t.amount AS amount
                FROM transactions t
                WHERE (t.owner_key = 'default' OR t.owner_key IS NULL)
                  AND t.transaction_date >= :startDate AND t.transaction_date < :endDate
            ) x
            GROUP BY x.yr, x.mo, x.tx_type
            """, nativeQuery = true)
    List<Object[]> aggregateMonthlyByTypeVisibleToDefaultOwner(@Param("startDate") LocalDate startDate,
                                                               @Param("endDate") LocalDate endDate);

    @Query(value = """
            SELECT x.yr AS yr, x.mo AS mo, x.tx_type AS tx_type, x.category AS category,
                   SUM(x.amount) AS total, COUNT(*) AS cnt
            FROM (
                SELECT CAST(EXTRACT(YEAR FROM t.transaction_date) AS INTEGER) AS yr,
                       CAST(EXTRACT(MONTH FROM t.transaction_date) AS INTEGER) AS mo,
                       t.type AS tx_type,
                       t.category AS category,
                       t.amount AS amount
                FROM transactions t
                WHERE t.owner_key = :ownerKey
                  AND t.transaction_date >= :startDate AND t.transaction_date < :endDate
            ) x
            GROUP BY x.yr, x.mo, x.tx_type, x.category
            """, nativeQuery = true)
    List<Object[]> aggregateYearly(@Param("ownerKey") String ownerKey,
                                   @Param("startDate") LocalDate startDate,
                                   @Param("endDate") LocalDate endDate);

    @Query(value = """
            SELECT x.yr AS yr, x.mo AS mo, x.tx_type AS tx_type, x.category AS category,
                   SUM(x.amount) AS total, COUNT(*) AS cnt
            FROM (
                SELECT CAST(EXTRACT(YEAR FROM t.transaction_date) AS INTEGER) AS yr,
                       CAST(EXTRACT(MONTH FROM t.transaction_date) AS INTEGER) AS mo,
                       t.type AS tx_type,
                       t.category AS category,
                       t.amount AS amount
                FROM transactions t
                WHERE (t.owner_key = 'default' OR t.owner_key IS NULL)
                  AND t.transaction_date >= :startDate AND t.transaction_date < :endDate
            ) x
            GROUP BY x.yr, x.mo, x.tx_type, x.category
            """, nativeQuery = true)
    List<Object[]> aggregateYearlyVisibleToDefaultOwner(@Param("startDate") LocalDate startDate,
                                                        @Param("endDate") LocalDate endDate);

    @Query(value = """
            SELECT t.merchant AS merchant, COUNT(*) AS cnt, SUM(t.amount) AS total
            FROM transactions t
            WHERE t.owner_key = :ownerKey
              AND t.type = 'EXPENSE'
              AND t.transaction_date >= :startDate AND t.transaction_date < :endDate
            GROUP BY t.merchant
            ORDER BY cnt DESC, total DESC
            LIMIT 5
            """, nativeQuery = true)
    List<Object[]> findTopExpenseMerchants(@Param("ownerKey") String ownerKey,
                                           @Param("startDate") LocalDate startDate,
                                           @Param("endDate") LocalDate endDate);

    @Query(value = """
            SELECT t.merchant AS merchant, COUNT(*) AS cnt, SUM(t.amount) AS total
            FROM transactions t
            WHERE (t.owner_key = 'default' OR t.owner_key IS NULL)
              AND t.type = 'EXPENSE'
              AND t.transaction_date >= :startDate AND t.transaction_date < :endDate
            GROUP BY t.merchant
            ORDER BY cnt DESC, total DESC
            LIMIT 5
            """, nativeQuery = true)
    List<Object[]> findTopExpenseMerchantsVisibleToDefaultOwner(@Param("startDate") LocalDate startDate,
                                                               @Param("endDate") LocalDate endDate);

    // ---- Stage 3: idempotency ----

    Optional<Transaction> findByOwnerKeyAndImageHash(String ownerKey, String imageHash);

    boolean existsByOwnerKeyAndTransactionDateAndAmountAndMerchant(String ownerKey, LocalDate transactionDate, BigDecimal amount, String merchant);

    boolean existsByOwnerKey(String ownerKey);

    List<Transaction> findByOwnerKey(String ownerKey);
}
