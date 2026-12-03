package com.vcube.teamexpensemanager.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonManagedReference;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "expenses71")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Expense {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String description;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	@Column(name = "currency", nullable = false, length = 3)
	private String currency = "INR";

	@Column(name = "original_amount", precision = 10, scale = 2)
	private BigDecimal originalAmount;

	@Column(name = "exchange_rate", precision = 12, scale = 6)
	private BigDecimal exchangeRate;

	@Column(nullable = false)
	private String category;

	@Column(nullable = false)
	private LocalDate expenseDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "split_type")
	private SplitType splitType = SplitType.EQUAL;

	@Enumerated(EnumType.STRING)
	@Column(name = "approval_status")
	private ApprovalStatus approvalStatus = ApprovalStatus.APPROVED;

	@ManyToOne
	@JoinColumn(name = "approved_by")
	@JsonIgnoreProperties({ "events", "password" })
	private User approvedBy;

	@Column(name = "approved_at")
	private LocalDateTime approvedAt;

	@Column(name = "rejection_reason", length = 300)
	private String rejectionReason;

	@Column(name = "vendor_name", length = 150)
	private String vendorName;

	@Column(name = "gstin", length = 20)
	private String gstin;

	@Column(name = "invoice_number", length = 80)
	private String invoiceNumber;

	@Column(name = "is_reimbursable")
	private Boolean isReimbursable = Boolean.TRUE;

	@ManyToOne
	@JoinColumn(name = "event_id", nullable = false)
	@JsonIgnoreProperties({ "members", "expenses" })
	private Event event;

	@ManyToOne
	@JoinColumn(name = "paid_by", nullable = false)
	@JsonIgnoreProperties({ "events", "password" })
	private User paidBy;

	@OneToMany(mappedBy = "expense", cascade = CascadeType.ALL, orphanRemoval = true)
	@JsonManagedReference("expense-splits")
	private List<ExpenseSplit> splits = new ArrayList<>();

	@OneToMany(mappedBy = "expense", cascade = CascadeType.ALL, orphanRemoval = true)
	@JsonManagedReference("expense-attachments")
	private List<ExpenseAttachment> attachments = new ArrayList<>();

	public void addSplit(ExpenseSplit split) {
		splits.add(split);
		split.setExpense(this);
	}

	public void clearSplits() {
		splits.clear();
	}
}
