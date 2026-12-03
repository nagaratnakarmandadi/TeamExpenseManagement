package com.vcube.teamexpensemanager.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.dto.ExpenseApprovalRequest;
import com.vcube.teamexpensemanager.dto.ExpenseRequest;
import com.vcube.teamexpensemanager.dto.ExpenseSplitRequest;
import com.vcube.teamexpensemanager.entity.ApprovalStatus;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.Expense;
import com.vcube.teamexpensemanager.entity.ExpenseSplit;
import com.vcube.teamexpensemanager.entity.Role;
import com.vcube.teamexpensemanager.entity.SplitType;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.EventRepository;
import com.vcube.teamexpensemanager.repository.ExpenseRepository;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.security.AccessControlService;
import com.vcube.teamexpensemanager.service.AuditService;
import com.vcube.teamexpensemanager.service.CurrencyFxService;
import com.vcube.teamexpensemanager.service.ExpenseService;
import com.vcube.teamexpensemanager.service.NotificationEmailService;

@Service
@Transactional
public class ExpenseServiceImpl implements ExpenseService {

	private static final Pattern GSTIN_PATTERN = Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$");

	@Autowired
	private ExpenseRepository expenseRepository;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired(required = false)
	private AccessControlService accessControlService;

	@Autowired(required = false)
	private AuditService auditService;

	@Autowired(required = false)
	private NotificationEmailService notificationEmailService;

	@Autowired(required = false)
	private CurrencyFxService currencyFxService;

	@Override
	public Expense createExpense(ExpenseRequest request) {
		Event event = eventRepository.findById(request.eventId())
				.orElseThrow(() -> new ResourceNotFoundException("Event with ID " + request.eventId() + " not found"));

		User paidByUser = userRepository.findById(request.userId())
				.orElseThrow(() -> new ResourceNotFoundException("User with ID " + request.userId() + " not found"));

		Expense expense = new Expense();
		applyExpenseMetadata(expense, request, event, paidByUser);

		if (Boolean.TRUE.equals(request.requireApproval())) {
			expense.setApprovalStatus(ApprovalStatus.PENDING);
			expense.setApprovedBy(null);
			expense.setApprovedAt(null);
		} else {
			expense.setApprovalStatus(ApprovalStatus.APPROVED);
		}

		SplitType splitType = request.splitType() != null ? request.splitType() : SplitType.EQUAL;
		expense.setSplitType(splitType);

		applySplits(expense, event, paidByUser, splitType, request.splits());

		Expense saved = expenseRepository.save(expense);
		if (auditService != null) {
			auditService.record(event.getId(), "EXPENSE", saved.getId(), "CREATED",
					"Recorded '" + saved.getDescription() + "' (₹" + saved.getAmount() + ", " + saved.getSplitType() + ")");
		}
		return saved;
	}

	@Override
	@Transactional(readOnly = true)
	public List<Expense> getAllExpenses() {
		List<Expense> all = expenseRepository.findAll();
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal()) || accessControlService == null) {
			return all;
		}
		User user = userRepository.findByEmail(auth.getName()).orElse(null);
		if (user == null) {
			return all;
		}
		return all.stream()
				.filter(exp -> exp.getEvent() != null && accessControlService.isEventParticipantOrCreator(exp.getEvent(), user))
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Expense getExpenseById(Long id) {
		return expenseRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Expense with ID " + id + " not found"));
	}

	@Override
	@Transactional(readOnly = true)
	public List<Expense> getExpensesByEvent(Long eventId) {
		if (!eventRepository.existsById(eventId)) {
			throw new ResourceNotFoundException("Event with ID " + eventId + " not found");
		}
		return expenseRepository.findByEventId(eventId);
	}

	@Override
	public Expense updateExpense(Long id, ExpenseRequest request) {
		Expense expense = getExpenseById(id);
		BigDecimal previousAmount = expense.getAmount();

		Event event = eventRepository.findById(request.eventId())
				.orElseThrow(() -> new ResourceNotFoundException("Event with ID " + request.eventId() + " not found"));

		User paidByUser = userRepository.findById(request.userId())
				.orElseThrow(() -> new ResourceNotFoundException("User with ID " + request.userId() + " not found"));

		applyExpenseMetadata(expense, request, event, paidByUser);

		// Prevent post-approval amount tampering: re-require approval if an approved/rejected amount changes
		boolean hadReviewDecision = expense.getApprovedBy() != null || expense.getApprovalStatus() == ApprovalStatus.REJECTED;
		boolean amountChanged = previousAmount == null || previousAmount.compareTo(expense.getAmount()) != 0;
		if (hadReviewDecision && amountChanged) {
			expense.setApprovalStatus(ApprovalStatus.PENDING);
			expense.setApprovedBy(null);
			expense.setApprovedAt(null);
			expense.setRejectionReason(null);
		}

		SplitType splitType = request.splitType() != null ? request.splitType() : SplitType.EQUAL;
		expense.setSplitType(splitType);

		// Clear existing splits and apply new ones
		expense.clearSplits();
		applySplits(expense, event, paidByUser, splitType, request.splits());

		Expense saved = expenseRepository.save(expense);
		if (auditService != null) {
			auditService.record(event.getId(), "EXPENSE", saved.getId(), "UPDATED",
					"Updated expense '" + saved.getDescription() + "' (₹" + saved.getAmount() + ")");
		}
		return saved;
	}

	@Override
	public Expense updateApprovalStatus(Long id, ExpenseApprovalRequest request) {
		Expense expense = getExpenseById(id);
		if (request.status() == ApprovalStatus.REJECTED
				&& (request.rejectionReason() == null || request.rejectionReason().isBlank())) {
			throw new BadRequestException("A rejection reason is required when rejecting an expense");
		}

		expense.setApprovalStatus(request.status());
		expense.setRejectionReason(request.status() == ApprovalStatus.REJECTED ? request.rejectionReason().trim() : null);

		if (request.status() == ApprovalStatus.APPROVED || request.status() == ApprovalStatus.REJECTED) {
			Authentication auth = SecurityContextHolder.getContext().getAuthentication();
			if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
				userRepository.findByEmail(auth.getName()).ifPresent(expense::setApprovedBy);
			}
			expense.setApprovedAt(LocalDateTime.now());
		} else {
			expense.setApprovedBy(null);
			expense.setApprovedAt(null);
		}

		Expense saved = expenseRepository.save(expense);
		if (auditService != null && saved.getEvent() != null) {
			String reasonSuffix = saved.getRejectionReason() != null ? " — " + saved.getRejectionReason() : "";
			auditService.record(saved.getEvent().getId(), "EXPENSE", saved.getId(), request.status().name(),
					"Marked '" + saved.getDescription() + "' as " + request.status().name() + reasonSuffix);
		}
		if (notificationEmailService != null
				&& (request.status() == ApprovalStatus.APPROVED || request.status() == ApprovalStatus.REJECTED)) {
			notificationEmailService.sendExpenseApprovalEmail(saved);
		}
		return saved;
	}

	@Override
	public void deleteExpense(Long id) {
		Expense expense = getExpenseById(id);
		Long eventId = expense.getEvent() != null ? expense.getEvent().getId() : null;
		String desc = expense.getDescription();
		expenseRepository.delete(expense);
		if (auditService != null) {
			auditService.record(eventId, "EXPENSE", id, "DELETED",
					"Deleted expense '" + desc + "'");
		}
	}

	private void applyExpenseMetadata(Expense expense, ExpenseRequest request, Event event, User paidByUser) {
		expense.setDescription(request.description().trim());

		String baseCurrency = event.getOrganization() != null && event.getOrganization().getBaseCurrency() != null
				? event.getOrganization().getBaseCurrency().trim().toUpperCase()
				: "INR";
		String srcCurrency = request.currency() != null && !request.currency().isBlank()
				? (currencyFxService != null
						? currencyFxService.normalizeSupportedCurrency(request.currency())
						: request.currency().trim().toUpperCase())
				: baseCurrency;

		BigDecimal originalAmount = request.amount().setScale(2, RoundingMode.HALF_UP);
		BigDecimal fxRate;
		if (srcCurrency.equals(baseCurrency)) {
			fxRate = BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP);
		} else if (request.exchangeRate() != null && request.exchangeRate().compareTo(BigDecimal.ZERO) > 0) {
			fxRate = request.exchangeRate().setScale(6, RoundingMode.HALF_UP);
		} else if (currencyFxService != null) {
			fxRate = currencyFxService.getRate(srcCurrency, baseCurrency);
		} else {
			fxRate = BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP);
		}
		BigDecimal normalizedAmount = originalAmount.multiply(fxRate).setScale(2, RoundingMode.HALF_UP);

		expense.setCurrency(srcCurrency);
		expense.setOriginalAmount(originalAmount);
		expense.setExchangeRate(fxRate);
		expense.setAmount(normalizedAmount);
		expense.setCategory(request.category().trim());
		expense.setExpenseDate(request.expenseDate());
		expense.setEvent(event);
		expense.setPaidBy(paidByUser);
		expense.setVendorName(request.vendorName() != null && !request.vendorName().isBlank() ? request.vendorName().trim() : null);
		expense.setInvoiceNumber(request.invoiceNumber() != null && !request.invoiceNumber().isBlank() ? request.invoiceNumber().trim() : null);
		expense.setIsReimbursable(request.isReimbursable() != null ? request.isReimbursable() : Boolean.TRUE);

		if (request.gstin() != null && !request.gstin().isBlank()) {
			String normalizedGstin = request.gstin().trim().toUpperCase();
			if (!GSTIN_PATTERN.matcher(normalizedGstin).matches()) {
				throw new BadRequestException("Invalid GSTIN format. Expected 15-character format like 29ABCDE1234F1Z5");
			}
			expense.setGstin(normalizedGstin);
		} else {
			expense.setGstin(null);
		}
	}

	private void applySplits(Expense expense, Event event, User paidByUser, SplitType splitType, List<ExpenseSplitRequest> splitRequests) {
		BigDecimal totalAmount = expense.getAmount();

		if (splitRequests == null || splitRequests.isEmpty()) {
			Set<User> members = event.getMembers();
			List<User> targetUsers = new ArrayList<>();
			if (members != null && !members.isEmpty()) {
				targetUsers.addAll(members);
			} else {
				targetUsers.add(paidByUser);
			}

			int count = targetUsers.size();
			BigDecimal countBd = new BigDecimal(count);
			BigDecimal baseAmount = totalAmount.divide(countBd, 2, RoundingMode.FLOOR);
			BigDecimal remainder = totalAmount.subtract(baseAmount.multiply(countBd));
			BigDecimal pct = new BigDecimal("100.00").divide(countBd, 2, RoundingMode.HALF_UP);

			for (int i = 0; i < count; i++) {
				User u = targetUsers.get(i);
				BigDecimal allocated = (i == 0) ? baseAmount.add(remainder) : baseAmount;
				ExpenseSplit split = new ExpenseSplit();
				split.setUser(u);
				split.setAllocatedAmount(allocated);
				split.setPercentage(pct);
				split.setSplitType(SplitType.EQUAL);
				expense.addSplit(split);
			}
			return;
		}

		if (splitType == SplitType.EQUAL) {
			int count = splitRequests.size();
			if (count == 0) {
				throw new BadRequestException("At least one participant must be selected for equal split");
			}
			BigDecimal countBd = new BigDecimal(count);
			BigDecimal baseAmount = totalAmount.divide(countBd, 2, RoundingMode.FLOOR);
			BigDecimal remainder = totalAmount.subtract(baseAmount.multiply(countBd));
			BigDecimal pct = new BigDecimal("100.00").divide(countBd, 2, RoundingMode.HALF_UP);

			for (int i = 0; i < count; i++) {
				ExpenseSplitRequest sr = splitRequests.get(i);
				User user = userRepository.findById(sr.userId())
						.orElseThrow(() -> new ResourceNotFoundException("User with ID " + sr.userId() + " not found"));
				BigDecimal allocated = (i == 0) ? baseAmount.add(remainder) : baseAmount;

				ExpenseSplit split = new ExpenseSplit();
				split.setUser(user);
				split.setAllocatedAmount(allocated);
				split.setPercentage(pct);
				split.setSplitType(SplitType.EQUAL);
				expense.addSplit(split);
			}
		} else if (splitType == SplitType.EXACT) {
			BigDecimal sumAllocated = BigDecimal.ZERO;
			List<ExpenseSplit> createdSplits = new ArrayList<>();

			for (ExpenseSplitRequest sr : splitRequests) {
				if (sr.allocatedAmount() == null || sr.allocatedAmount().compareTo(BigDecimal.ZERO) < 0) {
					throw new BadRequestException("Allocated amount for each participant must be non-negative");
				}
				User user = userRepository.findById(sr.userId())
						.orElseThrow(() -> new ResourceNotFoundException("User with ID " + sr.userId() + " not found"));

				BigDecimal allocated = sr.allocatedAmount().setScale(2, RoundingMode.HALF_UP);
				sumAllocated = sumAllocated.add(allocated);

				BigDecimal pct = totalAmount.compareTo(BigDecimal.ZERO) > 0
						? allocated.multiply(new BigDecimal("100")).divide(totalAmount, 2, RoundingMode.HALF_UP)
						: BigDecimal.ZERO;

				ExpenseSplit split = new ExpenseSplit();
				split.setUser(user);
				split.setAllocatedAmount(allocated);
				split.setPercentage(pct);
				split.setSplitType(SplitType.EXACT);
				createdSplits.add(split);
			}

			if (sumAllocated.compareTo(totalAmount) != 0) {
				throw new BadRequestException("Sum of split amounts (" + sumAllocated + ") must match total expense amount (" + totalAmount + ")");
			}

			createdSplits.forEach(expense::addSplit);

		} else if (splitType == SplitType.PERCENTAGE) {
			BigDecimal sumPct = BigDecimal.ZERO;
			for (ExpenseSplitRequest sr : splitRequests) {
				if (sr.percentage() == null || sr.percentage().compareTo(BigDecimal.ZERO) < 0) {
					throw new BadRequestException("Percentage for each participant must be non-negative");
				}
				sumPct = sumPct.add(sr.percentage());
			}

			if (sumPct.setScale(1, RoundingMode.HALF_UP).compareTo(new BigDecimal("100.0")) != 0) {
				throw new BadRequestException("Sum of split percentages (" + sumPct + "%) must equal 100%");
			}

			BigDecimal sumCalculated = BigDecimal.ZERO;
			List<ExpenseSplit> createdSplits = new ArrayList<>();

			for (ExpenseSplitRequest sr : splitRequests) {
				User user = userRepository.findById(sr.userId())
						.orElseThrow(() -> new ResourceNotFoundException("User with ID " + sr.userId() + " not found"));

				BigDecimal calculated = totalAmount.multiply(sr.percentage()).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
				sumCalculated = sumCalculated.add(calculated);

				ExpenseSplit split = new ExpenseSplit();
				split.setUser(user);
				split.setAllocatedAmount(calculated);
				split.setPercentage(sr.percentage().setScale(2, RoundingMode.HALF_UP));
				split.setSplitType(SplitType.PERCENTAGE);
				createdSplits.add(split);
			}

			BigDecimal diff = totalAmount.subtract(sumCalculated);
			if (diff.compareTo(BigDecimal.ZERO) != 0 && !createdSplits.isEmpty()) {
				ExpenseSplit first = createdSplits.get(0);
				first.setAllocatedAmount(first.getAllocatedAmount().add(diff));
			}

			createdSplits.forEach(expense::addSplit);
		}
	}
}
