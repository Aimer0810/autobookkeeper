package com.autobookkeeper.demo;

import com.autobookkeeper.config.DemoProperties;
import com.autobookkeeper.domain.ProcessingStatus;
import com.autobookkeeper.domain.Transaction;
import com.autobookkeeper.domain.TransactionType;
import com.autobookkeeper.repository.TransactionRepository;
import com.autobookkeeper.user.AppUser;
import com.autobookkeeper.user.AppUserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Read-only demo account: deterministic, synthetic ledger data for the past
 * twelve months so charts, monthly reports and the yearly report have content.
 * No real user data is involved and the account can never write through the API
 * (enforced in {@code ApiTokenFilter}).
 */
@Service
public class DemoAccountService {

    public static final String DEMO_USERNAME = "demo";
    public static final String DEMO_OWNER_KEY = "demo";

    private final DemoProperties properties;
    private final AppUserRepository appUserRepository;
    private final TransactionRepository transactionRepository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DemoAccountService(DemoProperties properties,
                              AppUserRepository appUserRepository,
                              TransactionRepository transactionRepository) {
        this.properties = properties;
        this.appUserRepository = appUserRepository;
        this.transactionRepository = transactionRepository;
    }

    public boolean enabled() {
        return Boolean.TRUE.equals(properties.enabled());
    }

    public boolean isDemoOwner(String ownerKey) {
        return DEMO_OWNER_KEY.equals(ownerKey);
    }

    /**
     * Creates the demo account and synthetic ledger if the feature is enabled
     * and the ledger is still empty. Safe to call on every startup.
     */
    public synchronized void ensureInitialized() {
        if (!enabled()) {
            return;
        }
        AppUser user = appUserRepository.findByUsername(DEMO_USERNAME).orElseGet(this::createDemoUser);
        if (!transactionRepository.existsByOwnerKey(DEMO_OWNER_KEY)) {
            transactionRepository.saveAll(buildSeedTransactions());
        }
    }

    public AppUser getDemoUser() {
        ensureInitialized();
        return appUserRepository.findByUsername(DEMO_USERNAME)
                .orElseThrow(() -> new IllegalStateException("Demo account is not enabled"));
    }

    private AppUser createDemoUser() {
        String randomPassword = UUID.randomUUID() + "-" + UUID.randomUUID();
        String randomToken = "demo-" + UUID.randomUUID();
        return appUserRepository.save(new AppUser(
                DEMO_USERNAME,
                passwordEncoder.encode(randomPassword),
                DEMO_OWNER_KEY,
                randomToken,
                Instant.now()
        ));
    }

    private List<Transaction> buildSeedTransactions() {
        Random random = new Random(20260101L);
        LocalDate today = LocalDate.now();
        YearMonth current = YearMonth.from(today);
        List<Transaction> rows = new ArrayList<>();

        for (int monthsBack = 11; monthsBack >= 0; monthsBack--) {
            YearMonth ym = current.minusMonths(monthsBack);
            int lastDay = ym.atEndOfMonth().getDayOfMonth();
            if (monthsBack == 0) {
                lastDay = today.getDayOfMonth();
            }

            addIfInRange(rows, ym, 1, 1, lastDay, "房租", "住房", "EXPENSE", new BigDecimal("3000.00"), "bill-import");
            addIfInRange(rows, ym, 10, 10, lastDay, "某科技有限公司（工资）", "收入", "INCOME", new BigDecimal("15000.00"), "bill-import");
            addIfInRange(rows, ym, 5, 5, lastDay, "中国移动话费", "生活缴费", "EXPENSE", new BigDecimal("79.00"), "bill-import");
            addIfInRange(rows, ym, 20, 20, lastDay, "北京地铁", "交通", "EXPENSE", new BigDecimal("6.00"), "ios-shortcuts");

            int expenseCount = 20 + random.nextInt(6);
            for (int i = 0; i < expenseCount; i++) {
                int day = 1 + random.nextInt(lastDay);
                Template t = TEMPLATES.get(random.nextInt(TEMPLATES.size()));
                BigDecimal amount = t.min()
                        .add(t.max().subtract(t.min()).multiply(BigDecimal.valueOf(random.nextDouble())))
                        .setScale(2, RoundingMode.HALF_UP);
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    amount = t.min().setScale(2, RoundingMode.HALF_UP);
                }
                String source = random.nextInt(4) == 0 ? "bill-import" : "ios-shortcuts";
                addTransaction(rows, ym, day, t.merchant(), t.category(), "EXPENSE", amount, source, 0.92 + random.nextDouble() * 0.07);
            }

            if (random.nextBoolean()) {
                int day = 1 + random.nextInt(lastDay);
                addTransaction(rows, ym, day, "微信红包", "转账", "EXPENSE", new BigDecimal("100.00"), "ios-shortcuts", 0.93);
            }
            if (random.nextInt(3) == 0) {
                int day = 1 + random.nextInt(lastDay);
                BigDecimal refund = BigDecimal.valueOf(20 + random.nextInt(180)).setScale(2, RoundingMode.HALF_UP);
                addTransaction(rows, ym, day, "京东商城（退款）", "收入", "INCOME", refund, "bill-import", 0.9);
            }
        }
        // Business days only for the commuting entries: drop entries created on a Sunday by the random pass.
        rows.removeIf(tx -> "北京地铁".equals(tx.getMerchant())
                && tx.getTransactionDate().getDayOfWeek() == DayOfWeek.SUNDAY);
        return rows;
    }

    private void addIfInRange(List<Transaction> rows, YearMonth ym, int minDay, int day, int lastDay,
                              String merchant, String category, String type, BigDecimal amount, String source) {
        if (day > lastDay) {
            return;
        }
        addTransaction(rows, ym, day, merchant, category, type, amount, source, 0.99);
    }

    private void addTransaction(List<Transaction> rows, YearMonth ym, int day, String merchant, String category,
                                String type, BigDecimal amount, String source, double confidence) {
        LocalDate date = ym.atDay(Math.min(day, ym.lengthOfMonth()));
        Instant createdAt = date.atTime(12, 0).toInstant(ZoneOffset.UTC);
        Transaction tx = new Transaction(
                date,
                amount,
                merchant,
                TransactionType.valueOf(type),
                category,
                "示例数据：" + merchant + " ¥" + amount,
                "{\"demo\":true}",
                Math.round(confidence * 100) / 100.0,
                ProcessingStatus.PROCESSED,
                source,
                createdAt
        );
        tx.assignOwner(DEMO_OWNER_KEY);
        rows.add(tx);
    }

    private record Template(String merchant, String category, BigDecimal min, BigDecimal max) {
    }

    private static final List<Template> TEMPLATES = List.of(
            t("瑞幸咖啡(中关村店)", "餐饮", "9.90", "19.90"),
            t("星巴克咖啡(国贸店)", "餐饮", "28.00", "42.00"),
            t("美团外卖", "餐饮", "22.00", "58.00"),
            t("麦当劳", "餐饮", "25.00", "48.00"),
            t("肯德基", "餐饮", "22.00", "45.00"),
            t("海底捞火锅", "餐饮", "128.00", "268.00"),
            t("滴滴出行", "交通", "12.00", "48.00"),
            t("高德打车", "交通", "15.00", "55.00"),
            t("中石化加油站", "交通", "200.00", "350.00"),
            t("京东商城", "购物", "39.00", "399.00"),
            t("淘宝", "购物", "19.90", "299.00"),
            t("山姆会员商店", "购物", "120.00", "480.00"),
            t("永辉超市", "购物", "35.00", "180.00"),
            t("国家电网电费", "生活缴费", "80.00", "180.00"),
            t("自来水费", "生活缴费", "30.00", "60.00"),
            t("网易云音乐会员", "娱乐", "15.00", "15.00"),
            t("爱奇艺会员", "娱乐", "25.00", "25.00"),
            t("猫眼电影", "娱乐", "45.00", "90.00"),
            t("同仁堂药房", "医疗", "25.00", "80.00"),
            t("医院挂号", "医疗", "50.00", "50.00")
    );

    private static Template t(String merchant, String category, String min, String max) {
        return new Template(merchant, category, new BigDecimal(min), new BigDecimal(max));
    }
}
