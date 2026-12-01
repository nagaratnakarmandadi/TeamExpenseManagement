package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.vcube.teamexpensemanager.dto.MemberBalanceDTO;
import com.vcube.teamexpensemanager.dto.SettlementRequest;
import com.vcube.teamexpensemanager.dto.SuggestedSettlementDTO;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.SettlementRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.service.BalanceService;

@ExtendWith(MockitoExtension.class)
class SettlementServiceImplTest {

    @Mock
    private SettlementRepository settlementRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BalanceService balanceService;

    @InjectMocks
    private SettlementServiceImpl settlementService;

    private Event event;
    private User alice;
    private User bob;
    private User charlie;

    @BeforeEach
    void setUp() {
        event = new Event();
        event.setId(5L);
        event.setEventName("Offsite");

        alice = new User();
        alice.setId(1L);
        alice.setName("Alice");
        alice.setUpiId("alice@okicici");

        bob = new User();
        bob.setId(2L);
        bob.setName("Bob");

        charlie = new User();
        charlie.setId(3L);
        charlie.setName("Charlie");
    }

    @Test
    void getSuggestedSettlements_simplifiesDebtsAndBuildsUpiDeepLink() {
        when(eventRepository.findById(5L)).thenReturn(Optional.of(event));
        when(balanceService.calculateEventBalances(5L)).thenReturn(List.of(
                new MemberBalanceDTO(1L, "Alice", "a@t.io", new BigDecimal("900.00"), new BigDecimal("300.00"), new BigDecimal("600.00"), "OWED_MONEY"),
                new MemberBalanceDTO(2L, "Bob", "b@t.io", BigDecimal.ZERO, new BigDecimal("400.00"), new BigDecimal("-400.00"), "IN_DEBT"),
                new MemberBalanceDTO(3L, "Charlie", "c@t.io", BigDecimal.ZERO, new BigDecimal("200.00"), new BigDecimal("-200.00"), "IN_DEBT")
        ));
        when(userRepository.findById(1L)).thenReturn(Optional.of(alice));
        when(userRepository.findById(2L)).thenReturn(Optional.of(bob));
        when(userRepository.findById(3L)).thenReturn(Optional.of(charlie));

        List<SuggestedSettlementDTO> suggestions = settlementService.getSuggestedSettlements(5L);

        assertThat(suggestions).hasSize(2);
        assertThat(suggestions.get(0).payerId()).isEqualTo(2L);
        assertThat(suggestions.get(0).payeeId()).isEqualTo(1L);
        assertThat(suggestions.get(0).amount()).isEqualByComparingTo("400.00");
        assertThat(suggestions.get(0).payeeUpiId()).isEqualTo("alice@okicici");
        assertThat(suggestions.get(0).upiDeepLink())
                .startsWith("upi://pay?pa=alice@okicici")
                .contains("am=400.00")
                .contains("cu=INR");

        assertThat(suggestions.get(1).payerId()).isEqualTo(3L);
        assertThat(suggestions.get(1).payeeId()).isEqualTo(1L);
        assertThat(suggestions.get(1).amount()).isEqualByComparingTo("200.00");
    }

    @Test
    void recordSettlement_samePayerAndPayee_throwsBadRequest() {
        SettlementRequest req = new SettlementRequest(5L, 1L, 1L, new BigDecimal("100.00"), "CASH", null, null);

        assertThatThrownBy(() -> settlementService.recordSettlement(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot be the same person");
    }
}
