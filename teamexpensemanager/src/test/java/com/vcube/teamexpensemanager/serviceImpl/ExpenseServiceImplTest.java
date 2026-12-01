package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.vcube.teamexpensemanager.dto.ExpenseApprovalRequest;
import com.vcube.teamexpensemanager.dto.ExpenseRequest;
import com.vcube.teamexpensemanager.dto.ExpenseSplitRequest;
import com.vcube.teamexpensemanager.entity.ApprovalStatus;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.Role;
import com.vcube.teamexpensemanager.entity.SplitType;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceImplTest {

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ExpenseServiceImpl expenseService;

    private Event event;
    private User user1;
    private User user2;
    private User user3;

    @BeforeEach
    void setUp() {
        user1 = new User();
        user1.setId(1L);
        user1.setName("Alice");
        user1.setEmail("alice@team.io");
        user1.setRole(Role.ADMIN);

        user2 = new User();
        user2.setId(2L);
        user2.setName("Bob");
        user2.setEmail("bob@team.io");
        user2.setRole(Role.MEMBER);

        user3 = new User();
        user3.setId(3L);
        user3.setName("Charlie");
        user3.setEmail("charlie@team.io");
        user3.setRole(Role.MEMBER);

        event = new Event();
        event.setId(10L);
        event.setEventName("Sprint Dinner");
        event.setLocation("Hyderabad");
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createExpense_equalSplitWithRemainder_assignsExtraPennyToFirstParticipant() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));
        when(userRepository.findById(3L)).thenReturn(Optional.of(user3));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseRequest req = new ExpenseRequest(
                "Cab Ride",
                new BigDecimal("100.00"),
                "Travel",
                LocalDate.of(2026, 12, 1),
                10L,
                1L,
                SplitType.EQUAL,
                List.of(
                        new ExpenseSplitRequest(1L, null, null),
                        new ExpenseSplitRequest(2L, null, null),
                        new ExpenseSplitRequest(3L, null, null)
                ),
                null, null, null, true, false
        );

        Expense saved = expenseService.createExpense(req);

        assertThat(saved.getAmount()).isEqualByComparingTo("100.00");
        assertThat(saved.getApprovalStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(saved.getSplits()).hasSize(3);
        assertThat(saved.getSplits().get(0).getAllocatedAmount()).isEqualByComparingTo("33.34");
        assertThat(saved.getSplits().get(1).getAllocatedAmount()).isEqualByComparingTo("33.33");
        assertThat(saved.getSplits().get(2).getAllocatedAmount()).isEqualByComparingTo("33.33");
    }

    @Test
    void createExpense_exactSplitMismatch_throwsBadRequest() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));

        ExpenseRequest req = new ExpenseRequest(
                "Hotel",
                new BigDecimal("500.00"),
                "Accommodation",
                LocalDate.of(2026, 12, 1),
                10L,
                1L,
                SplitType.EXACT,
                List.of(
                        new ExpenseSplitRequest(1L, new BigDecimal("200.00"), null),
                        new ExpenseSplitRequest(2L, new BigDecimal("250.00"), null)
                ),
                null, null, null, true, false
        );

        assertThatThrownBy(() -> expenseService.createExpense(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must match total expense amount");
    }

    @Test
    void createExpense_percentageSplitValid_calculatesExactShares() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseRequest req = new ExpenseRequest(
                "Team Lunch",
                new BigDecimal("1000.00"),
                "Food",
                LocalDate.of(2026, 12, 1),
                10L,
                1L,
                SplitType.PERCENTAGE,
                List.of(
                        new ExpenseSplitRequest(1L, null, new BigDecimal("60.0")),
                        new ExpenseSplitRequest(2L, null, new BigDecimal("40.0"))
                ),
                "Bawarchi",
                "36aabct1234f1z5",
                "INV-99",
                true,
                true
        );

        Expense saved = expenseService.createExpense(req);

        assertThat(saved.getApprovalStatus()).isEqualTo(ApprovalStatus.PENDING);
        assertThat(saved.getGstin()).isEqualTo("36AABCT1234F1Z5");
        assertThat(saved.getVendorName()).isEqualTo("Bawarchi");
        assertThat(saved.getSplits().get(0).getAllocatedAmount()).isEqualByComparingTo("600.00");
        assertThat(saved.getSplits().get(1).getAllocatedAmount()).isEqualByComparingTo("400.00");
    }

    @Test
    void createExpense_percentageSplitNot100_throwsBadRequest() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));

        ExpenseRequest req = new ExpenseRequest(
                "Snacks",
                new BigDecimal("200.00"),
                "Food",
                LocalDate.of(2026, 12, 1),
                10L,
                1L,
                SplitType.PERCENTAGE,
                List.of(
                        new ExpenseSplitRequest(1L, null, new BigDecimal("50.0")),
                        new ExpenseSplitRequest(2L, null, new BigDecimal("30.0"))
                ),
                null, null, null, true, false
        );

        assertThatThrownBy(() -> expenseService.createExpense(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must equal 100%");
    }

    @Test
    void createExpense_invalidGstin_throwsBadRequest() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));

        ExpenseRequest req = new ExpenseRequest(
                "Software",
                new BigDecimal("500.00"),
                "Tech",
                LocalDate.of(2026, 12, 1),
                10L,
                1L,
                SplitType.EQUAL,
                null,
                "Vendor",
                "BAD-GSTIN",
                null, true, false
        );

        assertThatThrownBy(() -> expenseService.createExpense(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid GSTIN format");
    }

    @Test
    void updateApprovalStatus_rejectedWithoutReason_throwsBadRequest() {
        Expense existing = new Expense();
        existing.setId(55L);
        existing.setApprovalStatus(ApprovalStatus.PENDING);
        when(expenseRepository.findById(55L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> expenseService.updateApprovalStatus(
                55L, new ExpenseApprovalRequest(ApprovalStatus.REJECTED, "  ")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("rejection reason is required");
    }

    @Test
    void updateApprovalStatus_approved_setsApproverAndTimestamp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice@team.io", "pwd", List.of()));

        Expense existing = new Expense();
        existing.setId(55L);
        existing.setApprovalStatus(ApprovalStatus.PENDING);
        when(expenseRepository.findById(55L)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail("alice@team.io")).thenReturn(Optional.of(user1));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        Expense updated = expenseService.updateApprovalStatus(
                55L, new ExpenseApprovalRequest(ApprovalStatus.APPROVED, null));

        assertThat(updated.getApprovalStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(updated.getApprovedBy()).isEqualTo(user1);
        assertThat(updated.getApprovedAt()).isNotNull();
        assertThat(updated.getRejectionReason()).isNull();
    }
}
