package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.vcube.teamexpensemanager.dto.ReceiptOcrResultDTO;

class ReceiptOcrServiceImplTest {

    private final ReceiptOcrServiceImpl ocrService = new ReceiptOcrServiceImpl("");

    @Test
    void parsesPlainTextReceiptFieldsAccurately() {
        String receipt = """
                Amazon Web Services India Pvt Ltd
                GSTIN: 29ABCDE1234F1Z5
                Invoice No: AWS-2026-409
                Date: 2026-12-01
                Grand Total: USD 149.99
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", "aws_cloud_bill.txt", "text/plain", receipt.getBytes(StandardCharsets.UTF_8));

        ReceiptOcrResultDTO result = ocrService.parseReceipt(file);

        assertThat(result.vendorName()).isEqualTo("Amazon Web Services India Pvt Ltd");
        assertThat(result.gstin()).isEqualTo("29ABCDE1234F1Z5");
        assertThat(result.invoiceNumber()).isEqualTo("AWS-2026-409");
        assertThat(result.expenseDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(result.amount()).isEqualByComparingTo("149.99");
        assertThat(result.currency()).isEqualTo("USD");
        assertThat(result.suggestedCategory()).isEqualTo("Tech");
    }

    @Test
    void parsesPdfTextOperatorsCleanly() {
        String fakePdf = """
                %PDF-1.4
                BT
                (Zomato Hyperpure Pvt Ltd) Tj
                (Invoice No: ZMT-9988) Tj
                (Total: INR 640.50) Tj
                ET
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", "dinner.pdf", "application/pdf", fakePdf.getBytes(StandardCharsets.UTF_8));

        ReceiptOcrResultDTO result = ocrService.parseReceipt(file);

        assertThat(result.vendorName()).isEqualTo("Zomato Hyperpure Pvt Ltd");
        assertThat(result.invoiceNumber()).isEqualTo("ZMT-9988");
        assertThat(result.amount()).isEqualByComparingTo("640.50");
        assertThat(result.currency()).isEqualTo("INR");
        assertThat(result.suggestedCategory()).isEqualTo("Food");
    }
}
