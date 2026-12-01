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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vcube.teamexpensemanager.dto.BudgetSummaryDTO;
import com.vcube.teamexpensemanager.dto.EventRequest;
import com.vcube.teamexpensemanager.dto.InvitationRequest;
import com.vcube.teamexpensemanager.dto.MemberBalanceDTO;
import com.vcube.teamexpensemanager.dto.SettlementRequest;
import com.vcube.teamexpensemanager.dto.SuggestedSettlementDTO;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventInvitation;
import com.vcube.teamexpensemanager.entity.EventStatus;
import com.vcube.teamexpensemanager.entity.Settlement;
import com.vcube.teamexpensemanager.service.BalanceService;
import com.vcube.teamexpensemanager.service.EventService;
import com.vcube.teamexpensemanager.service.InvitationService;
import com.vcube.teamexpensemanager.service.SettlementService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/events")
public class EventController {

	@Autowired
	private EventService eventService;

	@Autowired
	private BalanceService balanceService;

	@Autowired
	private SettlementService settlementService;

	@Autowired
	private InvitationService invitationService;

	@PostMapping
	public ResponseEntity<Event> createEvent(@Valid @RequestBody EventRequest eventReq) {
		return ResponseEntity.status(HttpStatus.CREATED).body(eventService.createEvent(eventReq));
	}

	@GetMapping
	public ResponseEntity<List<Event>> getAllevent() {
		return ResponseEntity.ok(eventService.getAllEvents());
	}

	@GetMapping("/{id}")
	@PreAuthorize("@accessControlService.canAccessEvent(#id)")
	public ResponseEntity<Event> getEvent(@PathVariable Long id) {
		return ResponseEntity.ok(eventService.getEventById(id));
	}

	@PutMapping("/{id}")
	@PreAuthorize("@accessControlService.canAccessEvent(#id)")
	public ResponseEntity<Event> updateEvent(@PathVariable Long id, @Valid @RequestBody EventRequest eventReq) {
		return ResponseEntity.ok(eventService.updateEvent(id, eventReq));
	}

	@PatchMapping("/{id}/status")
	@PreAuthorize("@accessControlService.canAccessEvent(#id)")
	public ResponseEntity<Event> updateEventStatus(@PathVariable Long id, @RequestParam EventStatus status) {
		return ResponseEntity.ok(eventService.updateEventStatus(id, status));
	}

	@GetMapping("/{id}/budget-summary")
	@PreAuthorize("@accessControlService.canAccessEvent(#id)")
	public ResponseEntity<BudgetSummaryDTO> getBudgetSummary(@PathVariable Long id) {
		return ResponseEntity.ok(eventService.getEventBudgetSummary(id));
	}

	@PostMapping("/{eventId}/members/{userId}")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<Event> addMember(@PathVariable Long eventId, @PathVariable Long userId) {
		return ResponseEntity.ok(eventService.addMember(eventId, userId));
	}

	@DeleteMapping("/{eventId}/members/{userId}")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<Event> removeMember(@PathVariable Long eventId, @PathVariable Long userId) {
		return ResponseEntity.ok(eventService.removeMember(eventId, userId));
	}

	@GetMapping("/{eventId}/balances")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<List<MemberBalanceDTO>> getEventBalances(@PathVariable Long eventId) {
		return ResponseEntity.ok(balanceService.calculateEventBalances(eventId));
	}

	@GetMapping("/{eventId}/settlements")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<List<Settlement>> getEventSettlements(@PathVariable Long eventId) {
		return ResponseEntity.ok(settlementService.getSettlementsByEvent(eventId));
	}

	@PostMapping("/{eventId}/settlements")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<Settlement> recordSettlement(
			@PathVariable Long eventId,
			@Valid @RequestBody SettlementRequest request) {
		SettlementRequest effectiveReq = request.eventId() != null && request.eventId().equals(eventId)
				? request
				: new SettlementRequest(
						eventId,
						request.payerId(),
						request.payeeId(),
						request.amount(),
						request.paymentMethod(),
						request.transactionRef(),
						request.notes());
		return ResponseEntity.status(HttpStatus.CREATED).body(settlementService.recordSettlement(effectiveReq));
	}

	@GetMapping("/{eventId}/suggested-settlements")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<List<SuggestedSettlementDTO>> getSuggestedSettlements(@PathVariable Long eventId) {
		return ResponseEntity.ok(settlementService.getSuggestedSettlements(eventId));
	}

	@PostMapping("/{eventId}/invitations")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<EventInvitation> sendInvitation(
			@PathVariable Long eventId,
			@Valid @RequestBody InvitationRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(invitationService.sendInvitation(eventId, request));
	}

	@GetMapping("/{eventId}/invitations")
	@PreAuthorize("@accessControlService.canAccessEvent(#eventId)")
	public ResponseEntity<List<EventInvitation>> getEventInvitations(@PathVariable Long eventId) {
		return ResponseEntity.ok(invitationService.getInvitationsForEvent(eventId));
	}
}
