package com.vcube.teamexpensemanager.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vcube.teamexpensemanager.dto.RecurringExpenseRequest;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.RecurringExpense;
import com.vcube.teamexpensemanager.service.RecurringExpenseService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/recurring-expenses")
public class RecurringExpenseController {

    @Autowired
    private RecurringExpenseService recurringExpenseService;

    @GetMapping
    public ResponseEntity<List<RecurringExpense>> getAllAccessible() {
        return ResponseEntity.ok(recurringExpenseService.getAccessibleRecurringExpenses());
    }

    @GetMapping("/event/{eventId}")
    @PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
    public ResponseEntity<List<RecurringExpense>> getByEvent(@PathVariable Long eventId) {
        return ResponseEntity.ok(recurringExpenseService.getRecurringExpensesByEvent(eventId));
    }

    @PostMapping
    @PreAuthorize("@accessControlService.canAccessEvent(#request.eventId())")
    public ResponseEntity<RecurringExpense> create(@Valid @RequestBody RecurringExpenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(recurringExpenseService.createRecurringExpense(request));
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<RecurringExpense> toggle(@PathVariable Long id) {
        return ResponseEntity.ok(recurringExpenseService.toggleActive(id));
    }

    @PostMapping("/{id}/run-now")
    public ResponseEntity<Expense> runNow(@PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(recurringExpenseService.runNow(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        recurringExpenseService.deleteRecurringExpense(id);
        return ResponseEntity.noContent().build();
    }
}
