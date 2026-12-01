package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;

class LocalReceiptStorageProviderTest {

    @TempDir
    Path tempDir;

    @Test
    void storeLoadAndDeleteRoundTripWorks() throws Exception {
        LocalReceiptStorageProvider provider = new LocalReceiptStorageProvider(tempDir.toString());
        assertThat(provider.getProviderName()).isEqualTo("local");

        byte[] content = "receipt-bytes-pdf".getBytes(StandardCharsets.UTF_8);
        String key = "expenses/42/sample_receipt.pdf";

        provider.store(key, new ByteArrayInputStream(content), content.length, "application/pdf");

        Resource loaded = provider.load(key, "sample_receipt.pdf");
        assertThat(loaded.exists()).isTrue();
        assertThat(loaded.getContentAsByteArray()).isEqualTo(content);

        provider.delete(key);
        assertThatThrownBy(() -> provider.load(key, "sample_receipt.pdf"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void storeRejectsPathTraversalKeys() {
        LocalReceiptStorageProvider provider = new LocalReceiptStorageProvider(tempDir.toString());
        assertThatThrownBy(() -> provider.store("../escape.png", new ByteArrayInputStream(new byte[] { 1 }), 1, "image/png"))
                .isInstanceOf(BadRequestException.class);
    }
}
