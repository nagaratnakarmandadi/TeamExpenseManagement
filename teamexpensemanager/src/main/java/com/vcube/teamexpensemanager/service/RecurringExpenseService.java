package com.vcube.teamexpensemanager.service;

import java.time.LocalDate;
import java.util.List;

import com.vcube.teamexpensemanager.dto.RecurringExpenseRequest;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.RecurringExpense;

public interface RecurringExpenseService {

    RecurringExpense createRecurringExpense(RecurringExpenseRequest request);

    List<RecurringExpense> getAccessibleRecurringExpenses();

    List<RecurringExpense> getRecurringExpensesByEvent(Long eventId);

    RecurringExpense toggleActive(Long id);

    Expense runNow(Long id);

    int processDueRecurringExpenses(LocalDate runDate);

    void deleteRecurringExpense(Long id);
}
