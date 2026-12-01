package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.vcube.teamexpensemanager.dto.BudgetSummaryDTO;
import com.vcube.teamexpensemanager.dto.EventRequest;
import com.vcube.teamexpensemanager.entity.ApprovalStatus;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventStatus;
import com.vcube.teamexpensemanager.entity.EventType;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class EventServiceImplTest {

    @Mock
    private EventRepository eventRepo;

    @Mock
    private UserRepository userRepo;

    @Mock
    private ExpenseRepository expenseRepo;

    @InjectMocks
    private EventServiceImpl eventService;

    private Event event;

    @BeforeEach
    void setUp() {
        event = new Event();
        event.setId(1L);
        event.setEventName("Annual Retreat");
        event.setLocation("Goa");
        event.setBudget(new BigDecimal("1000.00"));
        event.setStatus(EventStatus.ACTIVE);
        event.setEventType(EventType.OFFSITE);
    }

    @Test
    void getEventBudgetSummary_returnsWarningAt85PercentExcludingRejected() {
        Expense approved = new Expense();
        approved.setAmount(new BigDecimal("850.00"));
        approved.setApprovalStatus(ApprovalStatus.APPROVED);

        Expense rejected = new Expense();
        rejected.setAmount(new BigDecimal("500.00"));
        rejected.setApprovalStatus(ApprovalStatus.REJECTED);

        when(eventRepo.findById(1L)).thenReturn(Optional.of(event));
        when(expenseRepo.findByEventId(1L)).thenReturn(List.of(approved, rejected));

        BudgetSummaryDTO summary = eventService.getEventBudgetSummary(1L);

        assertThat(summary.totalSpent()).isEqualByComparingTo("850.00");
        assertThat(summary.remainingBudget()).isEqualByComparingTo("150.00");
        assertThat(summary.utilizationPercentage()).isEqualByComparingTo("85.00");
        assertThat(summary.alertLevel()).isEqualTo("WARNING");
    }

    @Test
    void getEventBudgetSummary_returnsExceededAt110Percent() {
        Expense exp = new Expense();
        exp.setAmount(new BigDecimal("1100.00"));
        exp.setApprovalStatus(ApprovalStatus.APPROVED);

        when(eventRepo.findById(1L)).thenReturn(Optional.of(event));
        when(expenseRepo.findByEventId(1L)).thenReturn(List.of(exp));

        BudgetSummaryDTO summary = eventService.getEventBudgetSummary(1L);

        assertThat(summary.alertLevel()).isEqualTo("EXCEEDED");
        assertThat(summary.remainingBudget()).isEqualByComparingTo("-100.00");
    }

    @Test
    void createEvent_endDateBeforeStartDate_throwsBadRequest() {
        EventRequest badReq = new EventRequest(
                "Invalid Trip",
                "Pune",
                null,
                EventType.TRIP,
                EventStatus.DRAFT,
                LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 5),
                new BigDecimal("5000.00")
        );

        assertThatThrownBy(() -> eventService.createEvent(badReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("End date cannot be earlier");
    }

    @Test
    void addMember_syncsBothOwningAndInverseSides() {
        User user = new User();
        user.setId(9L);
        user.setName("Dev");
        user.setEmail("dev@team.io");

        when(eventRepo.findById(1L)).thenReturn(Optional.of(event));
        when(userRepo.findById(9L)).thenReturn(Optional.of(user));
        when(userRepo.save(user)).thenReturn(user);
        when(eventRepo.save(event)).thenReturn(event);

        Event result = eventService.addMember(1L, 9L);

        assertThat(result.getMembers()).contains(user);
        assertThat(user.getEvents()).contains(event);
        verify(userRepo).save(user);
        verify(eventRepo).save(event);
    }
}
