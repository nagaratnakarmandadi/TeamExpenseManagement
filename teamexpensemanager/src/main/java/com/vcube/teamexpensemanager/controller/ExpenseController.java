package com.vcube.teamexpensemanager.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.vcube.teamexpensemanager.dto.ExpenseApprovalRequest;
import com.vcube.teamexpensemanager.dto.ExpenseRequest;
import com.vcube.teamexpensemanager.dto.ReceiptOcrResultDTO;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.ExpenseAttachment;
import com.vcube.teamexpensemanager.service.AttachmentService;
import com.vcube.teamexpensemanager.service.ExpenseService;
import com.vcube.teamexpensemanager.service.ReceiptOcrService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {

	@Autowired
	private ExpenseService expenseService;

	@Autowired
	private AttachmentService attachmentService;

	@Autowired
	private ReceiptOcrService receiptOcrService;

	@PostMapping(value = "/ocr-parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<ReceiptOcrResultDTO> parseReceiptOcr(@RequestParam("file") MultipartFile file) {
		return ResponseEntity.ok(receiptOcrService.parseReceipt(file));
	}

	@PostMapping
	@PreAuthorize("@accessControlService.canAccessEvent(#request.eventId())")
	public ResponseEntity<Expense> createExpense(@Valid @RequestBody ExpenseRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.createExpense(request));
	}

	@GetMapping
	public ResponseEntity<List<Expense>> getAllExpenses() {
		return ResponseEntity.ok(expenseService.getAllExpenses());
	}

	@GetMapping("/{id}")
	@PreAuthorize("@accessControlService.canAccessExpense(#id)")
	public ResponseEntity<Expense> getExpense(@PathVariable Long id) {
		return ResponseEntity.ok(expenseService.getExpenseById(id));
	}

	@GetMapping("/event/{eventId}")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<List<Expense>> getExpensesByEvent(@PathVariable Long eventId) {
		return ResponseEntity.ok(expenseService.getExpensesByEvent(eventId));
	}

	@PutMapping("/{id}")
	@PreAuthorize("@accessControlService.canAccessExpense(#id) and @accessControlService.canAccessEvent(#request.eventId())")
	public ResponseEntity<Expense> updateExpense(@PathVariable Long id, @Valid @RequestBody ExpenseRequest request) {
		return ResponseEntity.ok(expenseService.updateExpense(id, request));
	}

	@PatchMapping("/{id}/approval")
	@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER') and @accessControlService.canAccessExpense(#id)")
	public ResponseEntity<Expense> approveOrRejectExpense(
			@PathVariable Long id,
			@Valid @RequestBody ExpenseApprovalRequest request) {
		return ResponseEntity.ok(expenseService.updateApprovalStatus(id, request));
	}

	@DeleteMapping("/{id}")
	@PreAuthorize("@accessControlService.canAccessExpense(#id)")
	public ResponseEntity<Void> deleteExpense(@PathVariable Long id) {
		expenseService.deleteExpense(id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize("@accessControlService.canAccessExpense(#id)")
	public ResponseEntity<ExpenseAttachment> uploadAttachment(
			@PathVariable Long id,
			@RequestParam("file") MultipartFile file) {
		return ResponseEntity.status(HttpStatus.CREATED).body(attachmentService.uploadAttachment(id, file));
	}

	@GetMapping("/{id}/attachments")
	@PreAuthorize("@accessControlService.canAccessExpense(#id)")
	public ResponseEntity<List<ExpenseAttachment>> getExpenseAttachments(@PathVariable Long id) {
		return ResponseEntity.ok(attachmentService.getAttachmentsByExpense(id));
	}

	@GetMapping("/attachments/{attachmentId}/download")
	@PreAuthorize("@accessControlService.canAccessAttachment(#attachmentId)")
	public ResponseEntity<Resource> downloadAttachment(@PathVariable Long attachmentId) {
		ExpenseAttachment meta = attachmentService.getAttachmentById(attachmentId);
		Resource resource = attachmentService.loadAttachmentAsResource(attachmentId);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(meta.getContentType()))
				.header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + meta.getFileName() + "\"")
				.body(resource);
	}

	@DeleteMapping("/attachments/{attachmentId}")
	@PreAuthorize("@accessControlService.canAccessAttachment(#attachmentId)")
	public ResponseEntity<Void> deleteAttachment(@PathVariable Long attachmentId) {
		attachmentService.deleteAttachment(attachmentId);
		return ResponseEntity.noContent().build();
	}
}
