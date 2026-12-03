package com.vcube.teamexpensemanager.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vcube.teamexpensemanager.entity.RecurringExpense;

public interface RecurringExpenseRepository extends JpaRepository<RecurringExpense, Long> {

    List<RecurringExpense> findByEventIdOrderByNextRunDateAsc(Long eventId);

    List<RecurringExpense> findByActiveTrueAndNextRunDateLessThanEqual(LocalDate date);
}
