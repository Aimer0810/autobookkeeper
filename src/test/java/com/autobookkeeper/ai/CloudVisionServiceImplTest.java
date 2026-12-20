package com.autobookkeeper.ai;

import com.autobookkeeper.config.AutoBookkeeperProperties;
import com.autobookkeeper.domain.Bill;
import com.autobookkeeper.domain.TransactionType;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CloudVisionServiceImplTest {

    @Test
    void parsesBillJsonFromVisionResponse() {
        CloudVisionServiceImpl service = new CloudVisionServiceImpl(
                URI.create("http://localhost:0"), "{{API_KEY}}", "qwen3-vl-flash", 2500
        );

        Bill bill = service.parseBillJson("{\"date\":\"2026-05-25\",\"amount\":\"42.50\",\"merchant\":\"瑞幸咖啡\",\"type\":\"支出\",\"category\":\"餐饮\",\"confidence\":0.92,\"rawText\":\"支付给瑞幸咖啡 42.50\"}");

        assertThat(bill.date()).isEqualTo(LocalDate.of(2026, 5, 25));
        assertThat(bill.amount()).isEqualByComparingTo(new BigDecimal("42.50"));
        assertThat(bill.merchant()).isEqualTo("瑞幸咖啡");
        assertThat(bill.type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(bill.category()).isEqualTo("餐饮");
        assertThat(bill.confidence()).isEqualTo(0.92);
        assertThat(bill.needsReview()).isFalse();
    }

    @Test
    void parsesNegativeVisionAmountAsPositive() {
        CloudVisionServiceImpl service = new CloudVisionServiceImpl(
                URI.create("http://localhost:0"), "{{API_KEY}}", "qwen3-vl-plus", 2500
        );

        Bill bill = service.parseBillJson("{\"date\":\"2026-12-17\",\"amount\":\"-38.00\",\"merchant\":\"星巴克咖啡\",\"type\":\"支出\",\"category\":\"餐饮\",\"confidence\":0.98,\"rawText\":\"-38.00\"}");

        assertThat(bill.amount()).isEqualByComparingTo("38.00");
    }

    @Test
    void sendsImageToVisionApiAndParsesReturnedBillJson() throws IOException {
        AtomicReference<String> requestBody = new AtomicReference<>("");
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = """
                    {"choices":[{"message":{"content":"{\\"date\\":\\"2026-05-25\\",\\"amount\\":\\"12.80\\",\\"merchant\\":\\"麦当劳\\",\\"category\\":\\"餐饮\\",\\"confidence\\":0.91,\\"rawText\\":\\"麦当劳 12.80\\"}"}}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            URI endpoint = URI.create("http://localhost:" + server.getAddress().getPort() + "/v1/chat/completions");
            CloudVisionServiceImpl service = new CloudVisionServiceImpl(new AutoBookkeeperProperties(
                    "", "", "", "",
                    new AutoBookkeeperProperties.Ai("cloud", "real-test-key", 2500),
                    new AutoBookkeeperProperties.Privacy(false, true)
            ), endpoint);

            Bill bill = service.extractBillFromImage("image-bytes".getBytes());

            assertThat(requestBody.get()).contains("data:image/png;base64");
            assertThat(requestBody.get()).contains("提取支付截图账单");
            assertThat(bill.amount()).isEqualByComparingTo(new BigDecimal("12.80"));
            assertThat(bill.merchant()).isEqualTo("麦当劳");
            assertThat(bill.category()).isEqualTo("餐饮");
            assertThat(bill.needsReview()).isFalse();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void usesConfiguredVisionModelInRequestBody() {
        AutoBookkeeperProperties properties = new AutoBookkeeperProperties(
                "", "", "", "",
                new AutoBookkeeperProperties.Ai("cloud", "real-test-key", 2500, "https://example.com/v1/chat/completions", "qwen3-vl-flash"),
                new AutoBookkeeperProperties.Privacy(false, true)
        );
        CloudVisionServiceImpl service = new CloudVisionServiceImpl(properties, URI.create("https://example.com/v1/chat/completions"));

        String requestBody = service.buildVisionRequest("image-bytes".getBytes());

        assertThat(requestBody).contains("\"model\":\"qwen3-vl-flash\"");
        assertThat(requestBody).contains("\"max_tokens\":300");
        assertThat(requestBody).contains("type");
    }

    @Test
    void includesAccuracyGuidanceForChineseMerchantAndReviewConfidence() {
        AutoBookkeeperProperties properties = new AutoBookkeeperProperties(
                "", "", "", "",
                new AutoBookkeeperProperties.Ai("cloud", "real-test-key", 2500, "https://example.com/v1/chat/completions", "qwen3-vl-flash"),
                new AutoBookkeeperProperties.Privacy(false, true)
        );
        CloudVisionServiceImpl service = new CloudVisionServiceImpl(properties, URI.create("https://example.com/v1/chat/completions"));

        String requestBody = service.buildVisionRequest("image-bytes".getBytes());

        assertThat(requestBody).contains("拼音、英文、昵称原样返回");
        assertThat(requestBody).contains("如 ru zi ni sa，原样填入 merchant");
        assertThat(requestBody).contains("收入或支出不确定时用支出");
        assertThat(requestBody).contains("未知商家");
        assertThat(requestBody).contains("confidence<=0.74");
        assertThat(requestBody).contains("餐饮、交通、购物、住房、医疗、娱乐、生活缴费、转账、收入、其他、未分类");
    }

    @Test
    void includesComplexScreenshotGuidanceInRequestBody() {
        AutoBookkeeperProperties properties = new AutoBookkeeperProperties(
                "", "", "", "",
                new AutoBookkeeperProperties.Ai("cloud", "real-test-key", 2500, "https://example.com/v1/chat/completions", "qwen3-vl-flash"),
                new AutoBookkeeperProperties.Privacy(false, true)
        );
        CloudVisionServiceImpl service = new CloudVisionServiceImpl(properties, URI.create("https://example.com/v1/chat/completions"));

        String requestBody = service.buildVisionRequest("image-bytes".getBytes());

        assertThat(requestBody).contains("复杂截图");
        assertThat(requestBody).contains("忽略红包、奖励、优惠券、余额、额度、广告、按钮");
        assertThat(requestBody).contains("实付金额");
        assertThat(requestBody).contains("支付金额");
        assertThat(requestBody).contains("收款方");
        assertThat(requestBody).contains("交易时间");
        assertThat(requestBody).contains("月账单");
    }

    @Test
    void retriesWithStrictPromptWhenFirstVisionResultNeedsReview() throws IOException {
        AtomicInteger requestCount = new AtomicInteger();
        AtomicReference<String> secondRequestBody = new AtomicReference<>("");
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            int count = requestCount.incrementAndGet();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] response;
            if (count == 1) {
                response = """
                        {"choices":[{"message":{"content":"{\\"date\\":\\"2026-05-25\\",\\"amount\\":\\"0\\",\\"merchant\\":\\"未知商家\\",\\"category\\":\\"未分类\\",\\"confidence\\":0.2,\\"rawText\\":\\"复杂截图识别不确定\\"}"}}]}
                        """.getBytes(StandardCharsets.UTF_8);
            } else {
                secondRequestBody.set(body);
                response = """
                        {"choices":[{"message":{"content":"{\\"date\\":\\"2026-05-25\\",\\"amount\\":\\"50.21\\",\\"merchant\\":\\"美团月付\\",\\"category\\":\\"生活缴费\\",\\"confidence\\":0.82,\\"rawText\\":\\"美团月付 本周消费 50.21\\"}"}}]}
                        """.getBytes(StandardCharsets.UTF_8);
            }
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            URI endpoint = URI.create("http://localhost:" + server.getAddress().getPort() + "/v1/chat/completions");
            CloudVisionServiceImpl service = new CloudVisionServiceImpl(new AutoBookkeeperProperties(
                    "", "", "", "",
                    new AutoBookkeeperProperties.Ai("cloud", "real-test-key", 2500),
                    new AutoBookkeeperProperties.Privacy(false, true)
            ), endpoint);

            Bill bill = service.extractBillFromImage("image-bytes".getBytes());

            assertThat(requestCount.get()).isEqualTo(2);
            assertThat(secondRequestBody.get()).contains("严格复核模式");
            assertThat(bill.amount()).isEqualByComparingTo(new BigDecimal("50.21"));
            assertThat(bill.merchant()).isEqualTo("美团月付");
            assertThat(bill.needsReview()).isFalse();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void usesEnvironmentAiConfigurationWhenPropertiesRecordContainsDefaults() throws IOException {
        AtomicReference<String> authorization = new AtomicReference<>("");
        AtomicReference<String> requestBody = new AtomicReference<>("");
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = """
                    {"choices":[{"message":{"content":"{\\"date\\":\\"2026-05-25\\",\\"amount\\":\\"18.60\\",\\"merchant\\":\\"便利店\\",\\"category\\":\\"购物\\",\\"confidence\\":0.88,\\"rawText\\":\\"便利店 18.60\\"}"}}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            MockEnvironment environment = new MockEnvironment()
                    .withProperty("autobookkeeper.ai.api-key", "environment-test-key")
                    .withProperty("autobookkeeper.ai.endpoint", "http://localhost:" + server.getAddress().getPort() + "/v1/chat/completions")
                    .withProperty("autobookkeeper.ai.model", "qwen3-vl-flash")
                    .withProperty("autobookkeeper.ai.timeout-ms", "30000");
            CloudVisionServiceImpl service = new CloudVisionServiceImpl(new AutoBookkeeperProperties(
                    "", "", "", "",
                    new AutoBookkeeperProperties.Ai("cloud", "{{API_KEY}}", 2500),
                    new AutoBookkeeperProperties.Privacy(false, true)
            ), environment);

            Bill bill = service.extractBillFromImage("image-bytes".getBytes());

            assertThat(authorization.get()).isEqualTo("Bearer environment-test-key");
            assertThat(requestBody.get()).contains("\"model\":\"qwen3-vl-flash\"");
            assertThat(bill.amount()).isEqualByComparingTo(new BigDecimal("18.60"));
            assertThat(bill.needsReview()).isFalse();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void retriesServerErrorsWithBackoffThenSucceeds() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            int call = attempts.incrementAndGet();
            byte[] response;
            int status;
            if (call == 1) {
                status = 500;
                response = "server error".getBytes(StandardCharsets.UTF_8);
            } else {
                status = 200;
                response = """
                        {"choices":[{"message":{"content":"{\\"date\\":\\"2026-05-25\\",\\"amount\\":\\"12.80\\",\\"merchant\\":\\"麦当劳\\",\\"category\\":\\"餐饮\\",\\"confidence\\":0.91,\\"rawText\\":\\"麦当劳 12.80\\"}"}}]}
                        """.getBytes(StandardCharsets.UTF_8);
            }
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            URI endpoint = URI.create("http://localhost:" + server.getAddress().getPort() + "/v1/chat/completions");
            CloudVisionServiceImpl service = new CloudVisionServiceImpl(endpoint, "test-key", "test-model", 2500, 2, 1L);

            Bill bill = service.extractBillFromImage("image-bytes".getBytes());

            assertThat(attempts.get()).isEqualTo(2);
            assertThat(bill.merchant()).isEqualTo("麦当劳");
            assertThat(bill.needsReview()).isFalse();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void returnsReviewBillWhenRetriesAreExhausted() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            attempts.incrementAndGet();
            byte[] response = "unavailable".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(429, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            URI endpoint = URI.create("http://localhost:" + server.getAddress().getPort() + "/v1/chat/completions");
            CloudVisionServiceImpl service = new CloudVisionServiceImpl(endpoint, "test-key", "test-model", 2500, 1, 1L);

            Bill bill = service.extractBillFromImage("image-bytes".getBytes());

            assertThat(attempts.get()).isEqualTo(2);
            assertThat(bill.needsReview()).isTrue();
            assertThat(bill.rawText()).contains("云端视觉 API 调用失败");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void doesNotRetryNonRetryableClientErrors() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            attempts.incrementAndGet();
            byte[] response = "bad request".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(400, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            URI endpoint = URI.create("http://localhost:" + server.getAddress().getPort() + "/v1/chat/completions");
            CloudVisionServiceImpl service = new CloudVisionServiceImpl(endpoint, "test-key", "test-model", 2500, 2, 1L);

            Bill bill = service.extractBillFromImage("image-bytes".getBytes());

            // One call plus the existing strict-prompt retry; no transport/backoff retries on 4xx.
            assertThat(attempts.get()).isEqualTo(2);
            assertThat(bill.needsReview()).isTrue();
            assertThat(bill.rawText()).contains("400");
        } finally {
            server.stop(0);
        }
    }
}
