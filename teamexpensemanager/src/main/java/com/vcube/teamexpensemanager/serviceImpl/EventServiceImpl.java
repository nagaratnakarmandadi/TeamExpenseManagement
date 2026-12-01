package com.vcube.teamexpensemanager.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.dto.BudgetSummaryDTO;
import com.vcube.teamexpensemanager.dto.EventRequest;
import com.vcube.teamexpensemanager.entity.ApprovalStatus;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventStatus;
import com.vcube.teamexpensemanager.entity.EventType;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.service.EventService;

@Service
@Transactional
public class EventServiceImpl implements EventService {

	@Autowired
	private EventRepository eventRepo;

	@Autowired
	private UserRepository userRepo;

	@Autowired
	private ExpenseRepository expenseRepo;

	@Override
	public Event createEvent(EventRequest request) {
		validateDates(request);

		Event event = new Event();
		applyEventFields(event, request, true);

		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
			userRepo.findByEmail(auth.getName()).ifPresent(event::setCreatedBy);
		}

		return eventRepo.save(event);
	}

	@Override
	@Transactional(readOnly = true)
	public List<Event> getAllEvents() {
		return eventRepo.findAll();
	}

	@Override
	@Transactional(readOnly = true)
	public Event getEventById(Long id) {
		return eventRepo.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Event with ID " + id + " not found"));
	}

	@Override
	public Event updateEvent(Long id, EventRequest request) {
		validateDates(request);
		Event event = getEventById(id);
		applyEventFields(event, request, false);
		return eventRepo.save(event);
	}

	@Override
	public Event updateEventStatus(Long id, EventStatus status) {
		if (status == null) {
			throw new BadRequestException("Event status is required");
		}
		Event event = getEventById(id);
		event.setStatus(status);
		return eventRepo.save(event);
	}

	@Override
	@Transactional(readOnly = true)
	public BudgetSummaryDTO getEventBudgetSummary(Long id) {
		Event event = getEventById(id);
		List<Expense> expenses = expenseRepo.findByEventId(id);

		BigDecimal totalSpent = expenses.stream()
				.filter(exp -> exp.getApprovalStatus() != ApprovalStatus.REJECTED)
				.map(Expense::getAmount)
				.filter(amt -> amt != null)
				.reduce(BigDecimal.ZERO, BigDecimal::add)
				.setScale(2, RoundingMode.HALF_UP);

		BigDecimal budget = event.getBudget() != null
				? event.getBudget().setScale(2, RoundingMode.HALF_UP)
				: null;

		if (budget == null || budget.compareTo(BigDecimal.ZERO) <= 0) {
			return new BudgetSummaryDTO(
					event.getId(),
					event.getEventName(),
					budget,
					totalSpent,
					BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
					BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
					"NO_BUDGET",
					"No budget cap configured for this event.");
		}

		BigDecimal remaining = budget.subtract(totalSpent).setScale(2, RoundingMode.HALF_UP);
		BigDecimal utilization = totalSpent.multiply(new BigDecimal("100"))
				.divide(budget, 2, RoundingMode.HALF_UP);

		String alertLevel;
		String alertMessage;
		if (utilization.compareTo(new BigDecimal("100.00")) >= 0) {
			alertLevel = "EXCEEDED";
			alertMessage = "Budget exceeded! Spending is at " + utilization + "% of allocated budget.";
		} else if (utilization.compareTo(new BigDecimal("80.00")) >= 0) {
			alertLevel = "WARNING";
			alertMessage = "Approaching budget limit (" + utilization + "% utilized).";
		} else {
			alertLevel = "NORMAL";
			alertMessage = "Spending is within budget (" + utilization + "% utilized).";
		}

		return new BudgetSummaryDTO(
				event.getId(),
				event.getEventName(),
				budget,
				totalSpent,
				remaining,
				utilization,
				alertLevel,
				alertMessage);
	}

	@Override
	public Event addMember(Long eventId, Long userId) {
		Event event = getEventById(eventId);
		User user = userRepo.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User with ID " + userId + " not found"));

		event.getMembers().add(user);
		user.getEvents().add(event);
		userRepo.save(user);
		return eventRepo.save(event);
	}

	@Override
	public Event removeMember(Long eventId, Long userId) {
		Event event = getEventById(eventId);
		User user = userRepo.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User with ID " + userId + " not found"));

		event.getMembers().remove(user);
		user.getEvents().remove(event);
		userRepo.save(user);
		return eventRepo.save(event);
	}

	private void validateDates(EventRequest request) {
		if (request.startDate() != null && request.endDate() != null
				&& request.endDate().isBefore(request.startDate())) {
			throw new BadRequestException("End date cannot be earlier than start date");
		}
	}

	private void applyEventFields(Event event, EventRequest request, boolean isCreate) {
		event.setEventName(request.eventName().trim());
		event.setLocation(request.location().trim());
		event.setDescription(request.description() != null ? request.description().trim() : null);

		if (request.eventType() != null) {
			event.setEventType(request.eventType());
		} else if (isCreate && event.getEventType() == null) {
			event.setEventType(EventType.TEAM_PROJECT);
		}

		if (request.status() != null) {
			event.setStatus(request.status());
		} else if (isCreate && event.getStatus() == null) {
			event.setStatus(EventStatus.ACTIVE);
		}

		event.setStartDate(request.startDate());
		event.setEndDate(request.endDate());
		event.setBudget(request.budget() != null ? request.budget().setScale(2, RoundingMode.HALF_UP) : null);
	}
}
