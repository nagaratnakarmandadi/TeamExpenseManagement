package com.vcube.teamexpensemanager.serviceImpl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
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

@Service
@Transactional
public class AttachmentServiceImpl implements AttachmentService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif", "application/pdf"
    );

    private final Path uploadRoot;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private ExpenseAttachmentRepository attachmentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired(required = false)
    private AuditService auditService;

    public AttachmentServiceImpl(@Value("${app.upload.dir:uploads/receipts}") String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.uploadRoot);
        } catch (IOException ex) {
            throw new RuntimeException("Could not initialize receipt upload directory", ex);
        }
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

        String safeFileName = UUID.randomUUID() + "_" + originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path targetLocation = this.uploadRoot.resolve(safeFileName).normalize();
        if (!targetLocation.startsWith(this.uploadRoot)) {
            throw new BadRequestException("Invalid target storage path");
        }

        try {
            Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);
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
        attachment.setStoragePath(safeFileName);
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
        try {
            Path filePath = this.uploadRoot.resolve(attachment.getStoragePath()).normalize();
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new ResourceNotFoundException("Receipt file not found on storage: " + attachment.getFileName());
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Receipt file could not be read: " + attachment.getFileName());
        }
    }

    @Override
    public void deleteAttachment(Long attachmentId) {
        ExpenseAttachment attachment = getAttachmentById(attachmentId);
        Long eventId = attachment.getExpense() != null && attachment.getExpense().getEvent() != null
                ? attachment.getExpense().getEvent().getId() : null;
        String fileName = attachment.getFileName();
        try {
            Path filePath = this.uploadRoot.resolve(attachment.getStoragePath()).normalize();
            Files.deleteIfExists(filePath);
        } catch (IOException ex) {
            // Log or continue DB deletion cleanly
        }
        attachmentRepository.delete(attachment);
        if (auditService != null) {
            auditService.record(eventId, "ATTACHMENT", attachmentId, "RECEIPT_DELETED",
                    "Deleted receipt '" + fileName + "'");
        }
    }
}
