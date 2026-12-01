package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.ExpenseAttachment;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.repository.ExpenseAttachmentRepository;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.service.AuditService;
import com.vcube.teamexpensemanager.service.ReceiptStorageProvider;

@ExtendWith(MockitoExtension.class)
class AttachmentServiceImplTest {

    @Mock
    private ReceiptStorageProvider storageProvider;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private ExpenseAttachmentRepository attachmentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditService auditService;

    private AttachmentServiceImpl attachmentService;

    @BeforeEach
    void setUp() {
        attachmentService = new AttachmentServiceImpl(
                storageProvider, expenseRepository, attachmentRepository, userRepository, auditService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uploadLoadAndDeleteDelegateToConfiguredStorageProvider() {
        Event event = new Event();
        event.setId(5L);
        Expense expense = new Expense();
        expense.setId(12L);
        expense.setDescription("Airport Cab");
        expense.setEvent(event);

        User user = new User();
        user.setId(3L);
        user.setEmail("alice@demo.com");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice@demo.com", "N/A", List.of()));

        when(expenseRepository.findById(12L)).thenReturn(Optional.of(expense));
        when(userRepository.findByEmail("alice@demo.com")).thenReturn(Optional.of(user));
        when(storageProvider.getProviderName()).thenReturn("s3");
        when(attachmentRepository.save(any(ExpenseAttachment.class))).thenAnswer(inv -> {
            ExpenseAttachment saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        MockMultipartFile file = new MockMultipartFile(
                "file", "cab receipt.pdf", "application/pdf", "pdf-data".getBytes(StandardCharsets.UTF_8));

        ExpenseAttachment saved = attachmentService.uploadAttachment(12L, file);

        assertThat(saved.getStorageProvider()).isEqualTo("s3");
        assertThat(saved.getStoragePath()).startsWith("expenses/12/").endsWith("_cab_receipt.pdf");
        assertThat(saved.getUploadedBy()).isSameAs(user);
        verify(storageProvider).store(eq(saved.getStoragePath()), any(InputStream.class), anyLong(), eq("application/pdf"));

        when(attachmentRepository.findById(99L)).thenReturn(Optional.of(saved));
        Resource mockResource = new ByteArrayResource("pdf-data".getBytes(StandardCharsets.UTF_8));
        when(storageProvider.load(saved.getStoragePath(), "cab receipt.pdf")).thenReturn(mockResource);

        assertThat(attachmentService.loadAttachmentAsResource(99L)).isSameAs(mockResource);

        attachmentService.deleteAttachment(99L);
        verify(storageProvider).delete(saved.getStoragePath());
        verify(attachmentRepository).delete(saved);
    }

    @Test
    void uploadRejectsUnsupportedContentType() {
        Expense expense = new Expense();
        expense.setId(12L);
        when(expenseRepository.findById(12L)).thenReturn(Optional.of(expense));

        MockMultipartFile file = new MockMultipartFile(
                "file", "malware.sh", "application/x-sh", "#!/bin/sh".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> attachmentService.uploadAttachment(12L, file))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported file type");
    }
}
