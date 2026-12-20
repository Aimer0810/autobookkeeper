package com.autobookkeeper.accounting;

import com.autobookkeeper.domain.Bill;
import com.autobookkeeper.domain.TransactionType;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BillImportServiceTest {

    private final BillImportService service = new BillImportService();

    @Test
    void parsesWechatStyleCsvWithIncomeExpenseAndSkipsRefunds() {
        String csv = String.join("\n",
                "交易时间,交易类型,交易对方,商品,收/支,金额(元),当前状态",
                "2026-05-01 12:00:00,商户消费,早餐店,豆浆,支出,¥10.00,支付成功",
                "2026-05-02 08:30:00,商户消费,瑞幸咖啡,拿铁,支出,18.5,支付成功",
                "2026-05-03 09:00:00,转账,公司,工资,收入,5000.00,已收入",
                "2026-05-04 10:00:00,商户消费,京东,耳机,支出,299.00,已退款",
                "共 4 笔记录");

        List<Bill> bills = service.parse(csv.getBytes(StandardCharsets.UTF_8), "wechat.csv");

        assertThat(bills).hasSize(3);
        Bill breakfast = bills.get(0);
        assertThat(breakfast.date()).isEqualTo(LocalDate.of(2026, 5, 1));
        assertThat(breakfast.amount()).isEqualByComparingTo("10.00");
        assertThat(breakfast.merchant()).isEqualTo("早餐店");
        assertThat(breakfast.type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(bills.get(1).amount()).isEqualByComparingTo(new BigDecimal("18.5"));
        assertThat(bills.get(2).type()).isEqualTo(TransactionType.INCOME);
        assertThat(bills.get(2).amount()).isEqualByComparingTo("5000.00");
    }

    @Test
    void detectsGbkEncodedCsv() throws Exception {
        String csv = String.join("\n",
                "交易时间,交易对方,收/支,金额,当前状态",
                "2026-05-05 19:00:00,地铁,支出,4.00,支付成功");
        byte[] gbk = csv.getBytes(Charset.forName("GBK"));

        List<Bill> bills = service.parse(gbk, "alipay.csv");

        assertThat(bills).hasSize(1);
        assertThat(bills.get(0).merchant()).isEqualTo("地铁");
        assertThat(bills.get(0).amount()).isEqualByComparingTo("4.00");
    }

    @Test
    void parsesQuotedCsvFieldsWithCommas() {
        String csv = String.join("\n",
                "交易时间,交易对方,收/支,金额,当前状态",
                "2026-05-06 12:00:00,\"星巴克,国贸店\",支出,38.00,支付成功");

        List<Bill> bills = service.parse(csv.getBytes(StandardCharsets.UTF_8), "quoted.csv");

        assertThat(bills).hasSize(1);
        assertThat(bills.get(0).merchant()).isEqualTo("星巴克,国贸店");
    }

    @Test
    void parsesXlsxWorkbook() throws Exception {
        byte[] xlsx;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("账单");
            var header = sheet.createRow(0);
            String[] headers = {"交易时间", "交易对方", "收/支", "金额", "当前状态"};
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue("2026-05-07 20:00:00");
            row.createCell(1).setCellValue("电影院");
            row.createCell(2).setCellValue("支出");
            row.createCell(3).setCellValue(45.5);
            row.createCell(4).setCellValue("支付成功");
            workbook.write(out);
            xlsx = out.toByteArray();
        }

        List<Bill> bills = service.parse(xlsx, "bill.xlsx");

        assertThat(bills).hasSize(1);
        assertThat(bills.get(0).merchant()).isEqualTo("电影院");
        assertThat(bills.get(0).amount()).isEqualByComparingTo("45.50");
        assertThat(bills.get(0).date()).isEqualTo(LocalDate.of(2026, 5, 7));
    }

    @Test
    void rejectsFilesWithoutRecognizableHeader() {
        assertThatThrownBy(() -> service.parse("not a bill".getBytes(StandardCharsets.UTF_8), "bad.csv"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsHeaderOnlyOrAllFilteredRows() {
        String csv = String.join("\n",
                "交易时间,交易对方,收/支,金额,当前状态",
                "2026-05-08 10:00:00,京东,支出,0.00,支付成功");

        assertThatThrownBy(() -> service.parse(csv.getBytes(StandardCharsets.UTF_8), "empty.csv"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("未识别到有效交易记录");
    }
}
