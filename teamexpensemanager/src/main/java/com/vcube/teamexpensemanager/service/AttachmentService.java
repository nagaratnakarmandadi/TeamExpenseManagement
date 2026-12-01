package com.vcube.teamexpensemanager.service;

import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import com.vcube.teamexpensemanager.entity.ExpenseAttachment;

public interface AttachmentService {

    ExpenseAttachment uploadAttachment(Long expenseId, MultipartFile file);

    List<ExpenseAttachment> getAttachmentsByExpense(Long expenseId);

    ExpenseAttachment getAttachmentById(Long attachmentId);

    Resource loadAttachmentAsResource(Long attachmentId);

    void deleteAttachment(Long attachmentId);
}
