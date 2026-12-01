package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.vcube.teamexpensemanager.dto.MemberBalanceDTO;
import com.vcube.teamexpensemanager.entity.ApprovalStatus;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.ExpenseSplit;
import com.vcube.teamexpensemanager.entity.Settlement;
import com.vcube.teamexpensemanager.entity.SplitType;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.SettlementRepository;

@ExtendWith(MockitoExtension.class)
class BalanceServiceImplTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private SettlementRepository settlementRepository;

    @InjectMocks
    private BalanceServiceImpl balanceService;

    private User alice;
    private User bob;
    private Event event;

    @BeforeEach
    void setUp() {
        alice = new User();
        alice.setId(1L);
        alice.setName("Alice");
        alice.setEmail("alice@team.io");

        bob = new User();
        bob.setId(2L);
        bob.setName("Bob");
        bob.setEmail("bob@team.io");

        event = new Event();
        event.setId(10L);
        event.setEventName("Goa Trip");
        event.setMembers(Set.of(alice, bob));
    }

    @Test
    void calculateEventBalances_excludesRejectedExpensesAndFactorsSettlements() {
        // Expense 1: Alice pays 1000, split 500/500 (APPROVED)
        Expense e1 = new Expense();
        e1.setId(101L);
        e1.setAmount(new BigDecimal("1000.00"));
        e1.setPaidBy(alice);
        e1.setApprovalStatus(ApprovalStatus.APPROVED);
        e1.setSplits(List.of(
                new ExpenseSplit(1L, e1, alice, new BigDecimal("500.00"), new BigDecimal("50.00"), SplitType.EQUAL),
                new ExpenseSplit(2L, e1, bob, new BigDecimal("500.00"), new BigDecimal("50.00"), SplitType.EQUAL)
        ));

        // Expense 2: Bob pays 400 (REJECTED -> must be ignored!)
        Expense e2 = new Expense();
        e2.setId(102L);
        e2.setAmount(new BigDecimal("400.00"));
        e2.setPaidBy(bob);
        e2.setApprovalStatus(ApprovalStatus.REJECTED);
        e2.setSplits(List.of(
                new ExpenseSplit(3L, e2, alice, new BigDecimal("200.00"), new BigDecimal("50.00"), SplitType.EQUAL),
                new ExpenseSplit(4L, e2, bob, new BigDecimal("200.00"), new BigDecimal("50.00"), SplitType.EQUAL)
        ));

        // Settlement: Bob pays Alice 300
        Settlement s1 = new Settlement(1L, event, bob, alice, new BigDecimal("300.00"), "UPI", "REF1", null, LocalDateTime.now());

        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(expenseRepository.findByEventId(10L)).thenReturn(List.of(e1, e2));
        when(settlementRepository.findByEventId(10L)).thenReturn(List.of(s1));

        List<MemberBalanceDTO> balances = balanceService.calculateEventBalances(10L);

        MemberBalanceDTO aliceBal = balances.stream().filter(b -> b.userId().equals(1L)).findFirst().orElseThrow();
        MemberBalanceDTO bobBal = balances.stream().filter(b -> b.userId().equals(2L)).findFirst().orElseThrow();

        // Alice paid 1000, owed 500 + 300 received = net +200
        assertThat(aliceBal.netBalance()).isEqualByComparingTo("200.00");
        assertThat(aliceBal.status()).isEqualTo("OWED_MONEY");

        // Bob paid 300 (settlement), owed 500 = net -200
        assertThat(bobBal.netBalance()).isEqualByComparingTo("-200.00");
        assertThat(bobBal.status()).isEqualTo("IN_DEBT");
    }
}
