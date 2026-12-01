package com.vcube.teamexpensemanager.serviceImpl;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.ExpenseAttachment;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.ExpenseAttachmentRepository;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.service.AttachmentService;
import com.vcube.teamexpensemanager.service.AuditService;
import com.vcube.teamexpensemanager.service.ReceiptStorageProvider;

@Service
@Transactional
public class AttachmentServiceImpl implements AttachmentService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif", "application/pdf"
    );

    private final ReceiptStorageProvider storageProvider;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private ExpenseAttachmentRepository attachmentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired(required = false)
    private AuditService auditService;

    @Autowired
    public AttachmentServiceImpl(ReceiptStorageProvider storageProvider) {
        this.storageProvider = storageProvider;
    }

    AttachmentServiceImpl(
            ReceiptStorageProvider storageProvider,
            ExpenseRepository expenseRepository,
            ExpenseAttachmentRepository attachmentRepository,
            UserRepository userRepository,
            AuditService auditService) {
        this.storageProvider = storageProvider;
        this.expenseRepository = expenseRepository;
        this.attachmentRepository = attachmentRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Override
    public ExpenseAttachment uploadAttachment(Long expenseId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Receipt file cannot be empty");
        }

        Expense expense = expenseRepository.findById(expenseId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense with ID " + expenseId + " not found"));

        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "application/octet-stream";
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BadRequestException("Unsupported file type: " + contentType + ". Allowed: PNG, JPG, WEBP, GIF, PDF");
        }

        String originalName = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "receipt");
        if (originalName.contains("..")) {
            throw new BadRequestException("Invalid filename path sequence");
        }

        String objectKey = "expenses/" + expenseId + "/" + UUID.randomUUID() + "_" + originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        try (var inputStream = file.getInputStream()) {
            storageProvider.store(objectKey, inputStream, file.getSize(), contentType);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to store receipt file " + originalName, ex);
        }

        User uploader = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            uploader = userRepository.findByEmail(auth.getName()).orElse(null);
        }

        ExpenseAttachment attachment = new ExpenseAttachment();
        attachment.setExpense(expense);
        attachment.setFileName(originalName);
        attachment.setContentType(contentType);
        attachment.setFileSize(file.getSize());
        attachment.setStoragePath(objectKey);
        attachment.setStorageProvider(storageProvider.getProviderName());
        attachment.setUploadedAt(LocalDateTime.now());
        attachment.setUploadedBy(uploader);

        ExpenseAttachment saved = attachmentRepository.save(attachment);
        if (auditService != null && expense.getEvent() != null) {
            auditService.record(expense.getEvent().getId(), "ATTACHMENT", saved.getId(), "RECEIPT_UPLOADED",
                    "Uploaded receipt '" + saved.getFileName() + "' for '" + expense.getDescription() + "'");
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseAttachment> getAttachmentsByExpense(Long expenseId) {
        if (!expenseRepository.existsById(expenseId)) {
            throw new ResourceNotFoundException("Expense with ID " + expenseId + " not found");
        }
        return attachmentRepository.findByExpenseIdOrderByUploadedAtDesc(expenseId);
    }

    @Override
    @Transactional(readOnly = true)
    public ExpenseAttachment getAttachmentById(Long attachmentId) {
        return attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment with ID " + attachmentId + " not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public Resource loadAttachmentAsResource(Long attachmentId) {
        ExpenseAttachment attachment = getAttachmentById(attachmentId);
        return storageProvider.load(attachment.getStoragePath(), attachment.getFileName());
    }

    @Override
    public void deleteAttachment(Long attachmentId) {
        ExpenseAttachment attachment = getAttachmentById(attachmentId);
        Long eventId = attachment.getExpense() != null && attachment.getExpense().getEvent() != null
                ? attachment.getExpense().getEvent().getId() : null;
        String fileName = attachment.getFileName();
        storageProvider.delete(attachment.getStoragePath());
        attachmentRepository.delete(attachment);
        if (auditService != null) {
            auditService.record(eventId, "ATTACHMENT", attachmentId, "RECEIPT_DELETED",
                    "Deleted receipt '" + fileName + "'");
        }
    }
}
