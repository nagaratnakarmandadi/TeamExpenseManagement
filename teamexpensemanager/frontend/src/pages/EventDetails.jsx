import React, { useState, useEffect, useMemo, useCallback } from 'react';
import { useParams, Link } from 'react-router-dom';
import {
  ArrowLeft,
  MapPin,
  Users as UsersIcon,
  Receipt,
  UserPlus,
  UserMinus,
  Plus,
  Calendar,
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  X,
  DollarSign,
  Scale,
  ArrowRightLeft,
  History,
  Check,
  Edit3,
  Paperclip,
  Mail,
  QrCode,
  ShieldCheck,
  ThumbsUp,
  ThumbsDown,
  Copy,
  Activity
} from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import { eventService } from '../services/eventService';
import { expenseService } from '../services/expenseService';
import { userService } from '../services/userService';
import { authService } from '../services/authService';
import Modal from '../components/Modal';
import ConfirmDialog from '../components/ConfirmDialog';
import Loading from '../components/Loading';
import Badge from '../components/Badge';
import SplitCalculator from '../components/SplitCalculator';
import ReceiptAttachmentsModal from '../components/ReceiptAttachmentsModal';

const EVENT_TYPES = ['TEAM_PROJECT', 'TRIP', 'OFFSITE', 'DINNER', 'HOUSEHOLD', 'DEPARTMENT', 'OTHER'];
const EVENT_STATUSES = ['DRAFT', 'ACTIVE', 'COMPLETED', 'ARCHIVED'];

export default function EventDetails() {
  const { id } = useParams();
  const eventId = Number(id);
  const currentUser = authService.getUser();
  const canApprove = currentUser?.role === 'ADMIN' || currentUser?.role === 'MANAGER';

  const [event, setEvent] = useState(null);
  const [expenses, setExpenses] = useState([]);
  const [allUsers, setAllUsers] = useState([]);
  const [balances, setBalances] = useState([]);
  const [suggestedSettlements, setSuggestedSettlements] = useState([]);
  const [settlementsHistory, setSettlementsHistory] = useState([]);
  const [budgetSummary, setBudgetSummary] = useState(null);
  const [invitations, setInvitations] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [showBusinessOptions, setShowBusinessOptions] = useState(false);
  const [sendingReminders, setSendingReminders] = useState(false);
  const [loading, setLoading] = useState(true);

  const [activeTab, setActiveTab] = useState('expenses');

  // Edit Event Modal (Phase 5 & 6)
  const [isEditEventOpen, setIsEditEventOpen] = useState(false);
  const [editEventForm, setEditEventForm] = useState({
    eventName: '',
    location: '',
    description: '',
    eventType: 'TEAM_PROJECT',
    status: 'ACTIVE',
    startDate: '',
    endDate: '',
    budget: '',
  });
  const [isSavingEvent, setIsSavingEvent] = useState(false);

  // Add Member Modal
  const [isAddMemberModalOpen, setIsAddMemberModalOpen] = useState(false);
  const [selectedUserId, setSelectedUserId] = useState('');
  const [isAddingMember, setIsAddingMember] = useState(false);

  // Invite by Email Modal (Phase 9)
  const [isInviteModalOpen, setIsInviteModalOpen] = useState(false);
  const [inviteForm, setInviteForm] = useState({ email: '', message: '' });
  const [isSendingInvite, setIsSendingInvite] = useState(false);

  // Remove Member Confirm
  const [memberToRemove, setMemberToRemove] = useState(null);
  const [isRemovingMember, setIsRemovingMember] = useState(false);

  // Add Expense Modal with Splits, Tax/GSTIN & Optional Receipt (Phase 2, 7, 9, 10)
  const [isAddExpenseModalOpen, setIsAddExpenseModalOpen] = useState(false);
  const [newExpense, setNewExpense] = useState(() => ({
    description: '',
    amount: '',
    category: 'Food',
    expenseDate: new Date().toISOString().split('T')[0],
    userId: '',
    vendorName: '',
    gstin: '',
    invoiceNumber: '',
    isReimbursable: true,
    requireApproval: false,
  }));
  const [receiptFile, setReceiptFile] = useState(null);
  const [splitData, setSplitData] = useState({ splitType: 'EQUAL', splits: [], isValid: true, error: null });
  const [expenseFormErrors, setExpenseFormErrors] = useState({});
  const [isSubmittingExpense, setIsSubmittingExpense] = useState(false);

  // Receipt Attachments Modal (Phase 7)
  const [receiptsExpense, setReceiptsExpense] = useState(null);

  // Reject Expense Modal (Phase 9)
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectionReason, setRejectionReason] = useState('');
  const [isProcessingApproval, setIsProcessingApproval] = useState(false);

  // Settle Up Modal
  const [isSettleModalOpen, setIsSettleModalOpen] = useState(false);
  const [settleForm, setSettleForm] = useState({
    payerId: '',
    payeeId: '',
    amount: '',
    paymentMethod: 'UPI',
    transactionRef: '',
    notes: '',
  });
  const [isSubmittingSettle, setIsSubmittingSettle] = useState(false);

  // UPI QR Modal (Phase 10)
  const [upiQrTarget, setUpiQrTarget] = useState(null);

  const [feedback, setFeedback] = useState(null);

  const loadEventDetails = useCallback(async () => {
    try {
      setLoading(true);
      const [eventData, expensesData, usersData, balancesData, suggestedData, historyData, budgetData, inviteData, logsData] = await Promise.all([
        eventService.getEventById(eventId),
        expenseService.getExpensesByEvent(eventId),
        userService.getAllUsers(),
        eventService.getEventBalances(eventId).catch(() => []),
        eventService.getSuggestedSettlements(eventId).catch(() => []),
        eventService.getEventSettlements(eventId).catch(() => []),
        eventService.getBudgetSummary(eventId).catch(() => null),
        eventService.getEventInvitations(eventId).catch(() => []),
        eventService.getEventAuditLogs(eventId).catch(() => []),
      ]);
      setEvent(eventData);
      setShowBusinessOptions(['TEAM_PROJECT', 'OFFSITE', 'DEPARTMENT'].includes(eventData?.eventType || 'TEAM_PROJECT'));
      setExpenses(expensesData || []);
      setAllUsers(usersData || []);
      setBalances(balancesData || []);
      setSuggestedSettlements(suggestedData || []);
      setSettlementsHistory(historyData || []);
      setBudgetSummary(budgetData);
      setInvitations(inviteData || []);
      setAuditLogs(logsData || []);
    } catch (err) {
      setFeedback({ type: 'danger', message: err.message || 'Failed to fetch event details.' });
    } finally {
      setLoading(false);
    }
  }, [eventId]);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadEventDetails();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadEventDetails]);

  const showFeedback = (type, message) => {
    setFeedback({ type, message });
    setTimeout(() => setFeedback(null), 4500);
  };

  const formatCurrency = (val) => {
    return new Intl.NumberFormat('en-IN', {
      style: 'currency',
      currency: 'INR',
      maximumFractionDigits: 2,
    }).format(val || 0);
  };

  const availableUsers = useMemo(() => {
    if (!event || !event.members) return allUsers;
    const memberIds = new Set(event.members.map((m) => m.id));
    return allUsers.filter((u) => !memberIds.has(u.id));
  }, [allUsers, event]);

  const totalEventExpenses = useMemo(() => {
    return expenses
      .filter((item) => item.approvalStatus !== 'REJECTED')
      .reduce((sum, item) => sum + (Number(item.amount) || 0), 0);
  }, [expenses]);

  const memberCount = event?.members?.length || 0;
  const costPerMember = memberCount > 0 ? totalEventExpenses / memberCount : 0;

  // Edit Event Modal Handlers
  const openEditEventModal = () => {
    setEditEventForm({
      eventName: event.eventName || '',
      location: event.location || '',
      description: event.description || '',
      eventType: event.eventType || 'TEAM_PROJECT',
      status: event.status || 'ACTIVE',
      startDate: event.startDate || '',
      endDate: event.endDate || '',
      budget: event.budget != null ? String(event.budget) : '',
    });
    setIsEditEventOpen(true);
  };

  const handleSaveEvent = async (e) => {
    e.preventDefault();
    if (!editEventForm.eventName.trim() || !editEventForm.location.trim()) {
      showFeedback('danger', 'Event name and location are required.');
      return;
    }
    try {
      setIsSavingEvent(true);
      await eventService.updateEvent(eventId, {
        eventName: editEventForm.eventName.trim(),
        location: editEventForm.location.trim(),
        description: editEventForm.description.trim() || null,
        eventType: editEventForm.eventType,
        status: editEventForm.status,
        startDate: editEventForm.startDate || null,
        endDate: editEventForm.endDate || null,
        budget: editEventForm.budget ? Number(editEventForm.budget) : null,
      });
      showFeedback('success', 'Event settings and budget updated.');
      setIsEditEventOpen(false);
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to update event.');
    } finally {
      setIsSavingEvent(false);
    }
  };

  const handleStatusChange = async (newStatus) => {
    try {
      await eventService.updateEventStatus(eventId, newStatus);
      showFeedback('success', `Event status updated to ${newStatus}.`);
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to update event status.');
    }
  };

  // Add / Remove Member
  const handleAddMember = async (e) => {
    e.preventDefault();
    if (!selectedUserId) {
      showFeedback('danger', 'Please select a user to add.');
      return;
    }
    try {
      setIsAddingMember(true);
      await eventService.addMember(eventId, Number(selectedUserId));
      showFeedback('success', 'Team member added to event successfully.');
      setIsAddMemberModalOpen(false);
      setSelectedUserId('');
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to add member to event.');
    } finally {
      setIsAddingMember(false);
    }
  };

  const handleRemoveMember = async () => {
    if (!memberToRemove) return;
    try {
      setIsRemovingMember(true);
      await eventService.removeMember(eventId, memberToRemove.id);
      showFeedback('success', `Member "${memberToRemove.name}" removed from event.`);
      setMemberToRemove(null);
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to remove member from event.');
    } finally {
      setIsRemovingMember(false);
    }
  };

  // Invite Member (Phase 9)
  const handleSendInvitation = async (e) => {
    e.preventDefault();
    if (!inviteForm.email.trim()) {
      showFeedback('danger', 'Invitee email address is required.');
      return;
    }
    try {
      setIsSendingInvite(true);
      await eventService.sendInvitation(eventId, {
        email: inviteForm.email.trim(),
        message: inviteForm.message.trim() || null,
      });
      showFeedback('success', `Invitation sent to ${inviteForm.email}.`);
      setIsInviteModalOpen(false);
      setInviteForm({ email: '', message: '' });
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to send invitation.');
    } finally {
      setIsSendingInvite(false);
    }
  };

  // Expense Creation
  const validateExpenseForm = () => {
    const errors = {};
    if (!newExpense.description.trim()) errors.description = 'Description is required';
    if (!newExpense.amount || Number(newExpense.amount) <= 0) errors.amount = 'Valid amount is required';
    if (!newExpense.category.trim()) errors.category = 'Category is required';
    if (!newExpense.expenseDate) errors.expenseDate = 'Date is required';
    if (!newExpense.userId) errors.userId = 'Please select who paid';
    if (!splitData.isValid) errors.splits = splitData.error || 'Invalid splits configuration';
    setExpenseFormErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleCreateExpense = async (e) => {
    e.preventDefault();
    if (!validateExpenseForm()) return;

    try {
      setIsSubmittingExpense(true);
      const created = await expenseService.createExpense({
        description: newExpense.description.trim(),
        amount: Number(newExpense.amount),
        category: newExpense.category,
        expenseDate: newExpense.expenseDate,
        eventId: eventId,
        userId: Number(newExpense.userId),
        splitType: splitData.splitType,
        splits: splitData.splits,
        vendorName: newExpense.vendorName.trim() || null,
        gstin: newExpense.gstin.trim() || null,
        invoiceNumber: newExpense.invoiceNumber.trim() || null,
        isReimbursable: newExpense.isReimbursable,
        requireApproval: newExpense.requireApproval,
      });

      if (receiptFile && created?.id) {
        await expenseService.uploadAttachment(created.id, receiptFile);
      }

      showFeedback('success', `Expense "${newExpense.description}" recorded with ${splitData.splitType} split.`);
      setIsAddExpenseModalOpen(false);
      setReceiptFile(null);
      setNewExpense({
        description: '',
        amount: '',
        category: 'Food',
        expenseDate: new Date().toISOString().split('T')[0],
        userId: '',
        vendorName: '',
        gstin: '',
        invoiceNumber: '',
        isReimbursable: true,
        requireApproval: false,
      });
      setExpenseFormErrors({});
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to record expense.');
    } finally {
      setIsSubmittingExpense(false);
    }
  };

  // Approval Handlers (Phase 9)
  const handleApproveExpense = async (expId) => {
    try {
      setIsProcessingApproval(true);
      await expenseService.updateApprovalStatus(expId, { status: 'APPROVED', rejectionReason: null });
      showFeedback('success', `Expense #${expId} approved.`);
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to approve expense.');
    } finally {
      setIsProcessingApproval(false);
    }
  };

  const handleRejectExpense = async (e) => {
    e.preventDefault();
    if (!rejectTarget || !rejectionReason.trim()) {
      showFeedback('danger', 'Please provide a rejection reason.');
      return;
    }
    try {
      setIsProcessingApproval(true);
      await expenseService.updateApprovalStatus(rejectTarget.id, {
        status: 'REJECTED',
        rejectionReason: rejectionReason.trim(),
      });
      showFeedback('success', `Expense #${rejectTarget.id} rejected.`);
      setRejectTarget(null);
      setRejectionReason('');
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to reject expense.');
    } finally {
      setIsProcessingApproval(false);
    }
  };

  // Settlement Handlers
  const handleOpenSettleFromSuggestion = (suggestion) => {
    setSettleForm({
      payerId: String(suggestion.payerId),
      payeeId: String(suggestion.payeeId),
      amount: String(suggestion.amount),
      paymentMethod: 'UPI',
      transactionRef: '',
      notes: `Settlement between ${suggestion.payerName} and ${suggestion.payeeName}`,
    });
    setIsSettleModalOpen(true);
  };

  const handleRecordSettlement = async (e) => {
    e.preventDefault();
    if (!settleForm.payerId || !settleForm.payeeId || !settleForm.amount) {
      showFeedback('danger', 'Payer, payee, and settlement amount are required.');
      return;
    }
    try {
      setIsSubmittingSettle(true);
      await eventService.recordSettlement(eventId, {
        eventId: eventId,
        payerId: Number(settleForm.payerId),
        payeeId: Number(settleForm.payeeId),
        amount: Number(settleForm.amount),
        paymentMethod: settleForm.paymentMethod,
        transactionRef: settleForm.transactionRef,
        notes: settleForm.notes,
      });
      showFeedback('success', `Settlement of ${formatCurrency(settleForm.amount)} recorded successfully!`);
      setIsSettleModalOpen(false);
      await loadEventDetails();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to record settlement.');
    } finally {
      setIsSubmittingSettle(false);
    }
  };

  if (loading) {
    return <Loading message="Loading event information..." />;
  }

  if (!event) {
    return (
      <div className="card">
        <div className="empty-state">
          <AlertCircle size={36} color="var(--danger)" />
          <h3 className="empty-title">Event Not Found</h3>
          <p className="empty-desc">The requested event could not be found on the server.</p>
          <Link to="/events" className="btn btn-primary">Back to Events</Link>
        </div>
      </div>
    );
  }

  return (
    <div>
      {/* Navigation */}
      <div style={{ marginBottom: '16px', display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
        <Link to="/events" className="btn btn-secondary btn-sm" style={{ display: 'inline-flex', gap: '6px' }}>
          <ArrowLeft size={16} />
          <span>Back to All Events</span>
        </Link>

        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
          <span style={{ fontSize: '12px', color: 'var(--text-secondary)', fontWeight: 600 }}>Lifecycle Status:</span>
          <select
            className="form-control"
            style={{ width: 'auto', padding: '5px 10px', fontSize: '12px', fontWeight: 700 }}
            value={event.status || 'ACTIVE'}
            onChange={(e) => handleStatusChange(e.target.value)}
          >
            {EVENT_STATUSES.map((s) => (
              <option key={s} value={s}>{s}</option>
            ))}
          </select>
          <button className="btn btn-secondary btn-sm" onClick={openEditEventModal} style={{ gap: '5px' }}>
            <Edit3 size={14} />
            <span>Edit Event & Budget</span>
          </button>
        </div>
      </div>

      {/* Header */}
      <div className="page-header">
        <div className="page-header-left">
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
            <span className="badge badge-primary">Event #{event.id}</span>
            <span style={{ fontSize: '11px', fontWeight: 700, padding: '2px 8px', borderRadius: '12px', backgroundColor: '#F3F4F6', color: '#374151' }}>
              {event.eventType || 'TEAM_PROJECT'}
            </span>
            <div style={{ display: 'flex', alignItems: 'center', gap: '4px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              <MapPin size={15} color="var(--primary)" />
              <span>{event.location}</span>
            </div>
            {(event.startDate || event.endDate) && (
              <div style={{ display: 'flex', alignItems: 'center', gap: '4px', fontSize: '13px', color: 'var(--text-secondary)' }}>
                <Calendar size={14} color="var(--primary)" />
                <span>{event.startDate || 'TBD'} &rarr; {event.endDate || 'TBD'}</span>
              </div>
            )}
          </div>
          <h1 style={{ marginTop: '8px' }}>{event.eventName}</h1>
          {event.description && <p>{event.description}</p>}
        </div>

        <div className="page-actions">
          <button
            className="btn btn-secondary"
            onClick={() => {
              setSelectedUserId('');
              setIsAddMemberModalOpen(true);
            }}
          >
            <UserPlus size={16} />
            <span>Add Member</span>
          </button>

          <button
            className="btn btn-outline"
            onClick={() => {
              setSettleForm({
                payerId: event.members?.[0]?.id || '',
                payeeId: event.members?.[1]?.id || '',
                amount: '',
                paymentMethod: 'UPI',
                transactionRef: '',
                notes: '',
              });
              setIsSettleModalOpen(true);
            }}
          >
            <ArrowRightLeft size={16} />
            <span>Settle Up</span>
          </button>

          <button
            className="btn btn-primary"
            onClick={() => {
              setExpenseFormErrors({});
              setReceiptFile(null);
              setNewExpense({
                description: '',
                amount: '',
                category: 'Food',
                expenseDate: new Date().toISOString().split('T')[0],
                userId: event.members?.[0]?.id || allUsers?.[0]?.id || '',
                vendorName: '',
                gstin: '',
                invoiceNumber: '',
                isReimbursable: true,
                requireApproval: false,
              });
              setIsAddExpenseModalOpen(true);
            }}
          >
            <Plus size={16} />
            <span>Record Expense</span>
          </button>
        </div>
      </div>

      {/* Feedback Banner */}
      {feedback && (
        <div className={`alert alert-${feedback.type}`}>
          {feedback.type === 'danger' ? <AlertCircle size={20} /> : <CheckCircle2 size={20} />}
          <div style={{ flex: 1 }}>{feedback.message}</div>
          <button onClick={() => setFeedback(null)} style={{ color: 'inherit' }}>
            <X size={16} />
          </button>
        </div>
      )}

      {/* Phase 6: Budget Utilization Alert Banner */}
      {budgetSummary && (budgetSummary.alertLevel === 'WARNING' || budgetSummary.alertLevel === 'EXCEEDED') && (
        <div className={`alert ${budgetSummary.alertLevel === 'EXCEEDED' ? 'alert-danger' : 'alert-warning'}`}>
          <AlertTriangle size={20} />
          <div style={{ flex: 1 }}>
            <strong>{budgetSummary.alertLevel === 'EXCEEDED' ? 'Budget Exceeded Alert:' : 'Budget Threshold Alert (80%+):'}</strong>{' '}
            {budgetSummary.alertMessage} (Budget: {formatCurrency(budgetSummary.budget)} | Remaining: {formatCurrency(budgetSummary.remainingBudget)})
          </div>
        </div>
      )}

      {/* Metrics Row */}
      <section className="stat-cards-grid" style={{ marginBottom: '24px' }}>
        <div className="stat-card">
          <div className="stat-header">
            <span className="stat-title">Total Event Spending</span>
            <div className="stat-icon-wrapper" style={{ backgroundColor: 'var(--success-bg)', color: 'var(--success)' }}>
              <Receipt size={22} />
            </div>
          </div>
          <div>
            <div className="stat-value">{formatCurrency(totalEventExpenses)}</div>
            <div className="stat-footer">Across {expenses.filter((e) => e.approvalStatus !== 'REJECTED').length} active items</div>
          </div>
        </div>

        <div className="stat-card">
          <div className="stat-header">
            <span className="stat-title">Budget Utilization</span>
            <div className="stat-icon-wrapper" style={{
              backgroundColor: budgetSummary?.alertLevel === 'EXCEEDED' ? '#FEE2E2' : budgetSummary?.alertLevel === 'WARNING' ? '#FEF3C7' : '#E0F2FE',
              color: budgetSummary?.alertLevel === 'EXCEEDED' ? '#DC2626' : budgetSummary?.alertLevel === 'WARNING' ? '#D97706' : '#0284C7',
            }}>
              <DollarSign size={22} />
            </div>
          </div>
          <div>
            <div className="stat-value">
              {budgetSummary?.budget ? `${Number(budgetSummary.utilizationPercentage).toFixed(1)}%` : 'No Cap'}
            </div>
            <div className="stat-footer">
              {budgetSummary?.budget
                ? `Budget: ${formatCurrency(budgetSummary.budget)} (Rem: ${formatCurrency(budgetSummary.remainingBudget)})`
                : 'Click "Edit Event & Budget" to set cap'}
            </div>
          </div>
        </div>

        <div className="stat-card">
          <div className="stat-header">
            <span className="stat-title">Event Participants</span>
            <div className="stat-icon-wrapper" style={{ backgroundColor: 'var(--primary-light)', color: 'var(--primary)' }}>
              <UsersIcon size={22} />
            </div>
          </div>
          <div>
            <div className="stat-value">{memberCount}</div>
            <div className="stat-footer">Mean share: {formatCurrency(costPerMember)}</div>
          </div>
        </div>

        <div className="stat-card">
          <div className="stat-header">
            <span className="stat-title">Unsettled Debts</span>
            <div className="stat-icon-wrapper" style={{ backgroundColor: suggestedSettlements.length > 0 ? '#FEE2E2' : '#DCFCE7', color: suggestedSettlements.length > 0 ? '#DC2626' : '#16A34A' }}>
              <ArrowRightLeft size={22} />
            </div>
          </div>
          <div>
            <div className="stat-value">{suggestedSettlements.length}</div>
            <div className="stat-footer">{suggestedSettlements.length === 0 ? 'All settled up!' : 'Pending transfers'}</div>
          </div>
        </div>
      </section>

      {/* Tab Navigation */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', marginBottom: '20px', overflowX: 'auto' }}>
        {[
          { key: 'expenses', icon: Receipt, label: `Expenses (${expenses.length})` },
          { key: 'balances', icon: Scale, label: `Net Balances (${balances.length})` },
          { key: 'settle', icon: ArrowRightLeft, label: `Debt Simplification (${suggestedSettlements.length})` },
          { key: 'settlements', icon: History, label: `Settlements History (${settlementsHistory.length})` },
          { key: 'members', icon: UsersIcon, label: `Members & Invites (${memberCount})` },
          { key: 'audit', icon: Activity, label: `Audit Trail (${auditLogs.length})` },
        ].map((tab) => {
          const Icon = tab.icon;
          const active = activeTab === tab.key;
          return (
            <button
              key={tab.key}
              onClick={() => setActiveTab(tab.key)}
              style={{
                padding: '10px 16px',
                fontSize: '14px',
                fontWeight: 600,
                border: 'none',
                borderBottom: active ? '2px solid var(--primary)' : '2px solid transparent',
                color: active ? 'var(--primary)' : 'var(--text-secondary)',
                backgroundColor: 'transparent',
                cursor: 'pointer',
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                whiteSpace: 'nowrap',
              }}
            >
              <Icon size={16} />
              <span>{tab.label}</span>
            </button>
          );
        })}
      </div>

      {/* TAB 1: Expenses */}
      {activeTab === 'expenses' && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Event Expenses, Receipts & Approvals</h3>
              <p className="card-subtitle">Transactions, split shares, GST invoices, and manager approval states</p>
            </div>
            <button
              className="btn btn-primary btn-sm"
              onClick={() => setIsAddExpenseModalOpen(true)}
              style={{ gap: '4px' }}
            >
              <Plus size={14} />
              <span>Record Expense</span>
            </button>
          </div>
          <div className="card-body" style={{ padding: 0 }}>
            {expenses.length > 0 ? (
              <div style={{ overflowX: 'auto' }}>
                <table className="custom-table">
                  <thead>
                    <tr>
                      <th>Description & Tax</th>
                      <th>Category</th>
                      <th>Paid By</th>
                      <th>Split Breakdown</th>
                      <th>Approval</th>
                      <th>Receipts</th>
                      <th style={{ textAlign: 'right' }}>Amount</th>
                    </tr>
                  </thead>
                  <tbody>
                    {expenses.map((exp) => {
                      const status = exp.approvalStatus || 'APPROVED';
                      return (
                        <tr key={exp.id} style={{ opacity: status === 'REJECTED' ? 0.65 : 1 }}>
                          <td>
                            <div style={{ fontWeight: 600 }}>{exp.description}</div>
                            <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                              {exp.expenseDate} &bull; #{exp.id}
                              {exp.vendorName ? ` • ${exp.vendorName}` : ''}
                            </div>
                            {exp.gstin && (
                              <div style={{ fontSize: '10px', color: '#4F46E5', fontWeight: 600, marginTop: '2px' }}>
                                GSTIN: {exp.gstin} {exp.invoiceNumber ? `(${exp.invoiceNumber})` : ''}
                              </div>
                            )}
                          </td>
                          <td>
                            <Badge category={exp.category} />
                          </td>
                          <td>
                            <div style={{ fontSize: '13px', fontWeight: 600 }}>
                              {exp.paidBy?.name || 'Unknown'}
                            </div>
                          </td>
                          <td>
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                              <span style={{
                                fontSize: '10px',
                                fontWeight: 700,
                                padding: '1px 6px',
                                borderRadius: '10px',
                                width: 'fit-content',
                                backgroundColor: exp.splitType === 'PERCENTAGE' ? '#EDE9FE' : exp.splitType === 'EXACT' ? '#FEF3C7' : '#E0E7FF',
                                color: exp.splitType === 'PERCENTAGE' ? '#6D28D9' : exp.splitType === 'EXACT' ? '#B45309' : '#3730A3',
                              }}>
                                {exp.splitType || 'EQUAL'}
                              </span>
                              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', maxWidth: '240px' }}>
                                {exp.splits && exp.splits.length > 0 ? (
                                  exp.splits.map((s) => (
                                    <span
                                      key={s.id}
                                      style={{ fontSize: '11px', padding: '1px 6px', borderRadius: '4px', backgroundColor: '#F1F5F9', color: '#334155' }}
                                    >
                                      {s.user?.name?.split(' ')[0]}: <strong>₹{s.allocatedAmount}</strong>
                                    </span>
                                  ))
                                ) : (
                                  <span style={{ fontSize: '11px', color: '#94A3B8' }}>All members</span>
                                )}
                              </div>
                            </div>
                          </td>
                          <td>
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                              <span style={{
                                fontSize: '11px',
                                fontWeight: 700,
                                padding: '2px 8px',
                                borderRadius: '12px',
                                width: 'fit-content',
                                backgroundColor: status === 'APPROVED' ? '#DCFCE7' : status === 'REJECTED' ? '#FEE2E2' : '#FEF3C7',
                                color: status === 'APPROVED' ? '#16A34A' : status === 'REJECTED' ? '#DC2626' : '#B45309',
                              }}>
                                {status}
                              </span>
                              {exp.rejectionReason && (
                                <span style={{ fontSize: '10px', color: '#DC2626' }}>Reason: {exp.rejectionReason}</span>
                              )}
                              {canApprove && status === 'PENDING' && (
                                <div style={{ display: 'flex', gap: '4px', marginTop: '2px' }}>
                                  <button
                                    type="button"
                                    className="btn btn-sm"
                                    disabled={isProcessingApproval}
                                    onClick={() => handleApproveExpense(exp.id)}
                                    style={{ padding: '2px 8px', fontSize: '11px', backgroundColor: '#16A34A', color: '#FFF', gap: '3px' }}
                                  >
                                    <ThumbsUp size={11} /> Approve
                                  </button>
                                  <button
                                    type="button"
                                    className="btn btn-sm"
                                    disabled={isProcessingApproval}
                                    onClick={() => {
                                      setRejectTarget(exp);
                                      setRejectionReason('');
                                    }}
                                    style={{ padding: '2px 8px', fontSize: '11px', backgroundColor: '#DC2626', color: '#FFF', gap: '3px' }}
                                  >
                                    <ThumbsDown size={11} /> Reject
                                  </button>
                                </div>
                              )}
                            </div>
                          </td>
                          <td>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => setReceiptsExpense(exp)}
                              style={{ gap: '4px', padding: '4px 10px', fontSize: '12px' }}
                            >
                              <Paperclip size={13} />
                              <span>{exp.attachments?.length || 0}</span>
                            </button>
                          </td>
                          <td style={{ textAlign: 'right', fontWeight: 700, color: 'var(--text-primary)', fontSize: '14px' }}>
                            {formatCurrency(exp.amount)}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            ) : (
              <div className="empty-state">
                <Receipt size={32} color="var(--text-muted)" style={{ marginBottom: '8px' }} />
                <h4 className="empty-title">No expenses recorded for this event</h4>
                <p className="empty-desc">Record lunch bills, travel tickets, or hotel receipts.</p>
                <button className="btn btn-primary btn-sm" onClick={() => setIsAddExpenseModalOpen(true)}>
                  Add First Expense
                </button>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 2: Net Member Balances */}
      {activeTab === 'balances' && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Participant Net Balances</h3>
              <p className="card-subtitle">Real-time breakdown excluding rejected expenses</p>
            </div>
            <button className="btn btn-secondary btn-sm" onClick={loadEventDetails}>
              Recalculate
            </button>
          </div>
          <div className="card-body" style={{ padding: 0 }}>
            {balances.length > 0 ? (
              <div style={{ overflowX: 'auto' }}>
                <table className="custom-table">
                  <thead>
                    <tr>
                      <th>Member</th>
                      <th>Email</th>
                      <th style={{ textAlign: 'right' }}>Total Paid</th>
                      <th style={{ textAlign: 'right' }}>Total Owed</th>
                      <th style={{ textAlign: 'right' }}>Net Balance</th>
                      <th style={{ textAlign: 'center' }}>Settlement Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {balances.map((b) => (
                      <tr key={b.userId}>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <div style={{
                              width: '28px',
                              height: '28px',
                              borderRadius: '50%',
                              backgroundColor: 'var(--primary-light)',
                              color: 'var(--primary)',
                              fontWeight: 700,
                              fontSize: '12px',
                              display: 'flex',
                              alignItems: 'center',
                              justifyContent: 'center',
                            }}>
                              {(b.userName || 'U').charAt(0).toUpperCase()}
                            </div>
                            <span style={{ fontWeight: 600 }}>{b.userName}</span>
                          </div>
                        </td>
                        <td style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>{b.email}</td>
                        <td style={{ textAlign: 'right', fontWeight: 600, color: '#16A34A' }}>{formatCurrency(b.totalPaid)}</td>
                        <td style={{ textAlign: 'right', fontWeight: 600, color: '#DC2626' }}>{formatCurrency(b.totalOwed)}</td>
                        <td style={{ textAlign: 'right', fontWeight: 700, fontSize: '14px', color: b.netBalance > 0 ? '#16A34A' : b.netBalance < 0 ? '#DC2626' : 'var(--text-secondary)' }}>
                          {b.netBalance > 0 ? `+${formatCurrency(b.netBalance)}` : formatCurrency(b.netBalance)}
                        </td>
                        <td style={{ textAlign: 'center' }}>
                          <span style={{
                            fontSize: '11px',
                            fontWeight: 700,
                            padding: '3px 10px',
                            borderRadius: '12px',
                            backgroundColor: b.status === 'OWED_MONEY' ? '#DCFCE7' : b.status === 'IN_DEBT' ? '#FEE2E2' : '#F1F5F9',
                            color: b.status === 'OWED_MONEY' ? '#16A34A' : b.status === 'IN_DEBT' ? '#DC2626' : '#64748B',
                          }}>
                            {b.status === 'OWED_MONEY' ? 'Owed Money (Credit)' : b.status === 'IN_DEBT' ? 'Owes Money (Debit)' : 'Settled Up'}
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <div className="empty-state">
                <Scale size={32} color="var(--text-muted)" style={{ marginBottom: '8px' }} />
                <h4 className="empty-title">No balance data available</h4>
                <p className="empty-desc">Add event members and record expenses to calculate balances.</p>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 3: Debt Simplification & UPI Deep-Link QR */}
      {activeTab === 'settle' && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Smart Debt Simplification & UPI Pay</h3>
              <p className="card-subtitle">Minimized settlement transfers with instant UPI QR code generation</p>
            </div>
            <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
              {suggestedSettlements.length > 0 && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={sendingReminders}
                  onClick={async () => {
                    try {
                      setSendingReminders(true);
                      const res = await eventService.sendSettlementReminders(eventId);
                      showFeedback('success', res?.message || 'Settlement reminders dispatched.');
                    } catch (err) {
                      showFeedback('danger', err.message || 'Failed to send settlement reminders.');
                    } finally {
                      setSendingReminders(false);
                    }
                  }}
                >
                  <Mail size={14} />
                  <span>{sendingReminders ? 'Sending...' : 'Send Reminders'}</span>
                </button>
              )}
              <button
                className="btn btn-primary btn-sm"
                onClick={() => {
                  setSettleForm({
                    payerId: event.members?.[0]?.id || '',
                    payeeId: event.members?.[1]?.id || '',
                    amount: '',
                    paymentMethod: 'UPI',
                    transactionRef: '',
                    notes: '',
                  });
                  setIsSettleModalOpen(true);
                }}
              >
                <ArrowRightLeft size={14} />
                <span>Custom Settle Up</span>
              </button>
            </div>
          </div>
          <div className="card-body">
            {suggestedSettlements.length > 0 ? (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '8px' }}>
                  The following <strong>{suggestedSettlements.length} transaction(s)</strong> will settle all member debts:
                </div>

                {suggestedSettlements.map((s, idx) => (
                  <div
                    key={idx}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      padding: '16px 20px',
                      borderRadius: 'var(--radius-md)',
                      backgroundColor: '#F8FAFC',
                      border: '1px solid var(--border-color)',
                      flexWrap: 'wrap',
                      gap: '12px',
                    }}
                  >
                    <div style={{ display: 'flex', alignItems: 'center', gap: '14px' }}>
                      <div style={{
                        padding: '8px',
                        borderRadius: '50%',
                        backgroundColor: '#FEE2E2',
                        color: '#DC2626',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                      }}>
                        <ArrowRightLeft size={18} />
                      </div>
                      <div>
                        <div style={{ fontSize: '15px', fontWeight: 600, color: 'var(--text-primary)' }}>
                          <strong>{s.payerName}</strong> pays <strong>{s.payeeName}</strong>
                        </div>
                        <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                          {s.payeeUpiId ? `Payee UPI ID: ${s.payeeUpiId}` : 'Payee has not set a UPI ID yet (configure in Settings)'}
                        </div>
                      </div>
                    </div>

                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                      <div style={{ fontSize: '18px', fontWeight: 800, color: 'var(--primary)', marginRight: '6px' }}>
                        {formatCurrency(s.amount)}
                      </div>
                      {s.upiDeepLink && (
                        <button
                          className="btn btn-secondary btn-sm"
                          onClick={() => setUpiQrTarget(s)}
                          style={{ gap: '5px' }}
                        >
                          <QrCode size={14} />
                          <span>UPI QR</span>
                        </button>
                      )}
                      <button
                        className="btn btn-primary btn-sm"
                        onClick={() => handleOpenSettleFromSuggestion(s)}
                        style={{ gap: '6px' }}
                      >
                        <Check size={14} />
                        <span>Settle Up Now</span>
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            ) : (
              <div className="empty-state" style={{ padding: '36px' }}>
                <CheckCircle2 size={40} color="#16A34A" style={{ marginBottom: '12px' }} />
                <h4 className="empty-title" style={{ color: '#16A34A' }}>Everyone is completely settled up!</h4>
                <p className="empty-desc">No outstanding debts exist for this event.</p>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 4: Settlements History */}
      {activeTab === 'settlements' && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Settlement History</h3>
              <p className="card-subtitle">Verified payments recorded between team members</p>
            </div>
            <button className="btn btn-secondary btn-sm" onClick={loadEventDetails}>
              Refresh
            </button>
          </div>
          <div className="card-body" style={{ padding: 0 }}>
            {settlementsHistory.length > 0 ? (
              <div style={{ overflowX: 'auto' }}>
                <table className="custom-table">
                  <thead>
                    <tr>
                      <th>Settlement ID</th>
                      <th>Payer</th>
                      <th>Payee</th>
                      <th>Method</th>
                      <th>Reference / Notes</th>
                      <th>Settled Date</th>
                      <th style={{ textAlign: 'right' }}>Amount</th>
                    </tr>
                  </thead>
                  <tbody>
                    {settlementsHistory.map((sh) => (
                      <tr key={sh.id}>
                        <td style={{ fontWeight: 600 }}>#{sh.id}</td>
                        <td><span style={{ fontWeight: 600 }}>{sh.payer?.name || 'Unknown'}</span></td>
                        <td><span style={{ fontWeight: 600 }}>{sh.payee?.name || 'Unknown'}</span></td>
                        <td>
                          <span style={{ fontSize: '11px', fontWeight: 700, padding: '2px 8px', borderRadius: '12px', backgroundColor: '#E0F2FE', color: '#0284C7' }}>
                            {sh.paymentMethod}
                          </span>
                        </td>
                        <td style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
                          {sh.transactionRef && <div><strong>Ref:</strong> {sh.transactionRef}</div>}
                          {sh.notes && <div>{sh.notes}</div>}
                          {!sh.transactionRef && !sh.notes && '-'}
                        </td>
                        <td style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
                          {sh.settledAt ? new Date(sh.settledAt).toLocaleDateString() : '-'}
                        </td>
                        <td style={{ textAlign: 'right', fontWeight: 700, color: '#16A34A', fontSize: '14px' }}>
                          {formatCurrency(sh.amount)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <div className="empty-state">
                <History size={32} color="var(--text-muted)" style={{ marginBottom: '8px' }} />
                <h4 className="empty-title">No settlements recorded yet</h4>
                <p className="empty-desc">When members pay each other back, use the "Settle Up" button to record the payment.</p>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 5: Members & Email Invitations */}
      {activeTab === 'members' && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '20px' }}>
          <div className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">Event Members</h3>
                <p className="card-subtitle">{memberCount} registered participants</p>
              </div>
              <button className="btn btn-primary btn-sm" onClick={() => setIsAddMemberModalOpen(true)} style={{ gap: '4px' }}>
                <UserPlus size={14} />
                <span>Add Member</span>
              </button>
            </div>
            <div className="card-body" style={{ padding: 0 }}>
              {event.members && event.members.length > 0 ? (
                <div style={{ display: 'flex', flexDirection: 'column' }}>
                  {event.members.map((member) => (
                    <div
                      key={member.id}
                      style={{
                        padding: '14px 20px',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        borderBottom: '1px solid var(--border-light)',
                      }}
                    >
                      <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                        <div style={{
                          width: '32px',
                          height: '32px',
                          borderRadius: '50%',
                          backgroundColor: 'var(--primary-light)',
                          color: 'var(--primary)',
                          fontWeight: 700,
                          fontSize: '13px',
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'center',
                        }}>
                          {member.name ? member.name.charAt(0).toUpperCase() : 'U'}
                        </div>
                        <div>
                          <div style={{ fontSize: '14px', fontWeight: 600 }}>{member.name}</div>
                          <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                            {member.email} {member.upiId ? `• UPI: ${member.upiId}` : ''}
                          </div>
                        </div>
                      </div>

                      <button
                        className="btn-icon danger"
                        title="Remove member from event"
                        onClick={() => setMemberToRemove(member)}
                      >
                        <UserMinus size={15} />
                      </button>
                    </div>
                  ))}
                </div>
              ) : (
                <div className="empty-state">
                  <UsersIcon size={28} color="var(--text-muted)" style={{ marginBottom: '8px' }} />
                  <h4 style={{ fontSize: '14px', fontWeight: 600 }}>No members added yet</h4>
                  <p className="empty-desc" style={{ fontSize: '12px' }}>Assign team members or send email invitations.</p>
                </div>
              )}
            </div>
          </div>

          {/* Email Invitations Panel */}
          <div className="card">
            <div className="card-header">
              <div>
                <h3 className="card-title">Event Invitations</h3>
                <p className="card-subtitle">Invite colleagues or friends via email</p>
              </div>
              <button
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  setInviteForm({ email: '', message: '' });
                  setIsInviteModalOpen(true);
                }}
                style={{ gap: '4px' }}
              >
                <Mail size={14} />
                <span>Send Invite</span>
              </button>
            </div>
            <div className="card-body" style={{ padding: 0 }}>
              {invitations.length > 0 ? (
                <div style={{ display: 'flex', flexDirection: 'column' }}>
                  {invitations.map((inv) => (
                    <div
                      key={inv.id}
                      style={{
                        padding: '14px 20px',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        borderBottom: '1px solid var(--border-light)',
                        gap: '10px',
                      }}
                    >
                      <div>
                        <div style={{ fontSize: '14px', fontWeight: 600 }}>{inv.invitedEmail}</div>
                        <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                          Sent {inv.createdAt ? new Date(inv.createdAt).toLocaleDateString() : ''}
                          {inv.message ? ` • "${inv.message}"` : ''}
                        </div>
                      </div>
                      <span style={{
                        fontSize: '11px',
                        fontWeight: 700,
                        padding: '2px 8px',
                        borderRadius: '12px',
                        backgroundColor: inv.status === 'ACCEPTED' ? '#DCFCE7' : inv.status === 'DECLINED' ? '#FEE2E2' : '#FEF3C7',
                        color: inv.status === 'ACCEPTED' ? '#16A34A' : inv.status === 'DECLINED' ? '#DC2626' : '#B45309',
                      }}>
                        {inv.status}
                      </span>
                    </div>
                  ))}
                </div>
              ) : (
                <div className="empty-state">
                  <Mail size={28} color="var(--text-muted)" style={{ marginBottom: '8px' }} />
                  <h4 style={{ fontSize: '14px', fontWeight: 600 }}>No invitations sent</h4>
                  <p className="empty-desc" style={{ fontSize: '12px' }}>Invite team members so they can accept from their Events inbox.</p>
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* TAB 6: Event Activity & Audit Trail */}
      {activeTab === 'audit' && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Immutable Event Audit Trail</h3>
              <p className="card-subtitle">Chronological log of expenses, approvals, member updates, and settlements</p>
            </div>
          </div>
          <div className="card-body" style={{ padding: 0 }}>
            {auditLogs.length > 0 ? (
              <div style={{ overflowX: 'auto' }}>
                <table className="custom-table">
                  <thead>
                    <tr>
                      <th>Action</th>
                      <th>Summary</th>
                      <th>Performed By</th>
                      <th>Timestamp</th>
                    </tr>
                  </thead>
                  <tbody>
                    {auditLogs.map((log) => (
                      <tr key={log.id}>
                        <td>
                          <span className="badge badge-primary">{log.entityType} • {log.action}</span>
                        </td>
                        <td style={{ fontSize: '13px', fontWeight: 500 }}>{log.summary}</td>
                        <td style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                          <strong>{log.actorName || log.actorEmail}</strong>
                        </td>
                        <td style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                          {log.createdAt ? new Date(log.createdAt).toLocaleString() : '-'}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <div className="empty-state">
                <Activity size={32} color="var(--text-muted)" style={{ marginBottom: '8px' }} />
                <h4 className="empty-title">No recorded audit activity yet</h4>
                <p className="empty-desc">Actions performed on this event will automatically appear here.</p>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Edit Event & Budget Modal */}
      <Modal
        isOpen={isEditEventOpen}
        onClose={() => !isSavingEvent && setIsEditEventOpen(false)}
        title="Edit Event Details & Budget Cap"
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setIsEditEventOpen(false)} disabled={isSavingEvent}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary" onClick={handleSaveEvent} disabled={isSavingEvent}>
              {isSavingEvent ? 'Saving...' : 'Save Changes'}
            </button>
          </>
        }
      >
        <form onSubmit={handleSaveEvent}>
          <div className="form-group">
            <label className="form-label">Event Name <span className="req">*</span></label>
            <input
              type="text"
              className="form-control"
              value={editEventForm.eventName}
              onChange={(e) => setEditEventForm({ ...editEventForm, eventName: e.target.value })}
            />
          </div>
          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Location <span className="req">*</span></label>
              <input
                type="text"
                className="form-control"
                value={editEventForm.location}
                onChange={(e) => setEditEventForm({ ...editEventForm, location: e.target.value })}
              />
            </div>
            <div className="form-group">
              <label className="form-label">Budget Cap (₹)</label>
              <input
                type="number"
                step="0.01"
                min="0"
                className="form-control"
                value={editEventForm.budget}
                onChange={(e) => setEditEventForm({ ...editEventForm, budget: e.target.value })}
              />
            </div>
          </div>
          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Event Type</label>
              <select
                className="form-control"
                value={editEventForm.eventType}
                onChange={(e) => setEditEventForm({ ...editEventForm, eventType: e.target.value })}
              >
                {EVENT_TYPES.map((t) => <option key={t} value={t}>{t}</option>)}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label">Lifecycle Status</label>
              <select
                className="form-control"
                value={editEventForm.status}
                onChange={(e) => setEditEventForm({ ...editEventForm, status: e.target.value })}
              >
                {EVENT_STATUSES.map((s) => <option key={s} value={s}>{s}</option>)}
              </select>
            </div>
          </div>
          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Start Date</label>
              <input
                type="date"
                className="form-control"
                value={editEventForm.startDate}
                onChange={(e) => setEditEventForm({ ...editEventForm, startDate: e.target.value })}
              />
            </div>
            <div className="form-group">
              <label className="form-label">End Date</label>
              <input
                type="date"
                className="form-control"
                value={editEventForm.endDate}
                onChange={(e) => setEditEventForm({ ...editEventForm, endDate: e.target.value })}
              />
            </div>
          </div>
          <div className="form-group">
            <label className="form-label">Description</label>
            <textarea
              rows={2}
              className="form-control"
              value={editEventForm.description}
              onChange={(e) => setEditEventForm({ ...editEventForm, description: e.target.value })}
            />
          </div>
        </form>
      </Modal>

      {/* Send Email Invitation Modal */}
      <Modal
        isOpen={isInviteModalOpen}
        onClose={() => !isSendingInvite && setIsInviteModalOpen(false)}
        title={`Invite Participant to ${event.eventName}`}
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setIsInviteModalOpen(false)} disabled={isSendingInvite}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary" onClick={handleSendInvitation} disabled={isSendingInvite}>
              {isSendingInvite ? 'Sending...' : 'Send Invitation'}
            </button>
          </>
        }
      >
        <form onSubmit={handleSendInvitation}>
          <div className="form-group">
            <label className="form-label">Recipient Email <span className="req">*</span></label>
            <input
              type="email"
              className="form-control"
              placeholder="colleague@company.com"
              value={inviteForm.email}
              onChange={(e) => setInviteForm({ ...inviteForm, email: e.target.value })}
              autoFocus
            />
          </div>
          <div className="form-group">
            <label className="form-label">Personal Note (Optional)</label>
            <textarea
              rows={2}
              className="form-control"
              placeholder="Join our shared expense workspace for this event..."
              value={inviteForm.message}
              onChange={(e) => setInviteForm({ ...inviteForm, message: e.target.value })}
            />
          </div>
        </form>
      </Modal>

      {/* Add Member Modal */}
      <Modal
        isOpen={isAddMemberModalOpen}
        onClose={() => !isAddingMember && setIsAddMemberModalOpen(false)}
        title="Add Member to Event"
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setIsAddMemberModalOpen(false)} disabled={isAddingMember}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary" onClick={handleAddMember} disabled={isAddingMember || availableUsers.length === 0}>
              {isAddingMember ? 'Adding...' : 'Add Member'}
            </button>
          </>
        }
      >
        <form onSubmit={handleAddMember}>
          <div className="form-group">
            <label className="form-label">Select Team Member <span className="req">*</span></label>
            {availableUsers.length > 0 ? (
              <select className="form-control" value={selectedUserId} onChange={(e) => setSelectedUserId(e.target.value)} autoFocus>
                <option value="">-- Choose a user --</option>
                {availableUsers.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.name} ({u.email})
                  </option>
                ))}
              </select>
            ) : (
              <div style={{ fontSize: '13px', color: 'var(--text-secondary)', padding: '10px 0' }}>
                All registered users have already been added to this event.
              </div>
            )}
          </div>
        </form>
      </Modal>

      {/* Remove Member Confirmation */}
      <ConfirmDialog
        isOpen={!!memberToRemove}
        title="Remove Member"
        message={`Are you sure you want to remove "${memberToRemove?.name}" from this event?`}
        confirmLabel="Remove"
        isDanger={true}
        isLoading={isRemovingMember}
        onConfirm={handleRemoveMember}
        onCancel={() => !isRemovingMember && setMemberToRemove(null)}
      />

      {/* Add Expense Modal with SplitCalculator + Business/Tax + Receipt Upload */}
      <Modal
        isOpen={isAddExpenseModalOpen}
        onClose={() => !isSubmittingExpense && setIsAddExpenseModalOpen(false)}
        title={`Record Expense for ${event.eventName}`}
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setIsAddExpenseModalOpen(false)} disabled={isSubmittingExpense}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary" onClick={handleCreateExpense} disabled={isSubmittingExpense || !splitData.isValid}>
              {isSubmittingExpense ? 'Saving...' : 'Record Expense'}
            </button>
          </>
        }
      >
        <form onSubmit={handleCreateExpense}>
          <div className="form-group">
            <label className="form-label">Description <span className="req">*</span></label>
            <input
              type="text"
              className={`form-control ${expenseFormErrors.description ? 'is-invalid' : ''}`}
              placeholder="e.g., Team Lunch, Flight Tickets"
              value={newExpense.description}
              onChange={(e) => setNewExpense({ ...newExpense, description: e.target.value })}
              autoFocus
            />
            {expenseFormErrors.description && <div className="form-error">{expenseFormErrors.description}</div>}
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
            <div className="form-group">
              <label className="form-label">Amount (₹) <span className="req">*</span></label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                className={`form-control ${expenseFormErrors.amount ? 'is-invalid' : ''}`}
                placeholder="0.00"
                value={newExpense.amount}
                onChange={(e) => setNewExpense({ ...newExpense, amount: e.target.value })}
              />
              {expenseFormErrors.amount && <div className="form-error">{expenseFormErrors.amount}</div>}
            </div>

            <div className="form-group">
              <label className="form-label">Category <span className="req">*</span></label>
              <select
                className="form-control"
                value={newExpense.category}
                onChange={(e) => setNewExpense({ ...newExpense, category: e.target.value })}
              >
                <option value="Food">Food & Dining</option>
                <option value="Travel">Travel & Fuel</option>
                <option value="Accommodation">Accommodation</option>
                <option value="Tech">Tech & Subscriptions</option>
                <option value="Entertainment">Entertainment</option>
                <option value="Office">Office Supplies</option>
                <option value="Other">Other</option>
              </select>
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
            <div className="form-group">
              <label className="form-label">Expense Date <span className="req">*</span></label>
              <input
                type="date"
                className="form-control"
                value={newExpense.expenseDate}
                onChange={(e) => setNewExpense({ ...newExpense, expenseDate: e.target.value })}
              />
            </div>

            <div className="form-group">
              <label className="form-label">Paid By <span className="req">*</span></label>
              <select
                className={`form-control ${expenseFormErrors.userId ? 'is-invalid' : ''}`}
                value={newExpense.userId}
                onChange={(e) => setNewExpense({ ...newExpense, userId: e.target.value })}
              >
                <option value="">-- Who paid? --</option>
                {(event.members && event.members.length > 0 ? event.members : allUsers).map((u) => (
                  <option key={u.id} value={u.id}>{u.name}</option>
                ))}
              </select>
              {expenseFormErrors.userId && <div className="form-error">{expenseFormErrors.userId}</div>}
            </div>
          </div>

          {/* Context-Aware Business / GST / Approval Metadata */}
          <div style={{ padding: '12px', backgroundColor: '#F8FAFC', borderRadius: '8px', border: '1px solid var(--border-color)', marginBottom: '12px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}>
              <label style={{ display: 'flex', alignItems: 'center', gap: '6px', cursor: 'pointer', color: 'var(--primary)', fontWeight: 600, fontSize: '12px' }}>
                <Paperclip size={13} />
                <span>{receiptFile ? receiptFile.name : 'Attach Receipt (PNG/JPG/PDF)'}</span>
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp,image/gif,application/pdf"
                  onChange={(e) => setReceiptFile(e.target.files?.[0] || null)}
                  style={{ display: 'none' }}
                />
              </label>

              <button
                type="button"
                onClick={() => setShowBusinessOptions(!showBusinessOptions)}
                style={{ fontSize: '12px', fontWeight: 600, color: 'var(--primary)', background: 'none', border: 'none', cursor: 'pointer', padding: 0 }}
              >
                {showBusinessOptions ? 'Hide Tax / Approval Options' : '+ Add GSTIN / Vendor / Approval'}
              </button>
            </div>

            {showBusinessOptions && (
              <div style={{ marginTop: '12px', paddingTop: '12px', borderTop: '1px solid var(--border-color)' }}>
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: '10px', marginBottom: '10px' }}>
                  <input
                    type="text"
                    className="form-control"
                    placeholder="Vendor Name"
                    value={newExpense.vendorName}
                    onChange={(e) => setNewExpense({ ...newExpense, vendorName: e.target.value })}
                    style={{ fontSize: '12px', padding: '7px 10px' }}
                  />
                  <input
                    type="text"
                    className="form-control"
                    placeholder="GSTIN (15-char)"
                    value={newExpense.gstin}
                    onChange={(e) => setNewExpense({ ...newExpense, gstin: e.target.value.toUpperCase() })}
                    style={{ fontSize: '12px', padding: '7px 10px' }}
                  />
                  <input
                    type="text"
                    className="form-control"
                    placeholder="Invoice #"
                    value={newExpense.invoiceNumber}
                    onChange={(e) => setNewExpense({ ...newExpense, invoiceNumber: e.target.value })}
                    style={{ fontSize: '12px', padding: '7px 10px' }}
                  />
                </div>

                <div style={{ display: 'flex', gap: '16px', flexWrap: 'wrap', alignItems: 'center', fontSize: '12px' }}>
                  <label style={{ display: 'flex', alignItems: 'center', gap: '6px', cursor: 'pointer' }}>
                    <input
                      type="checkbox"
                      checked={newExpense.isReimbursable}
                      onChange={(e) => setNewExpense({ ...newExpense, isReimbursable: e.target.checked })}
                    />
                    <span>Reimbursable Claim</span>
                  </label>

                  <label style={{ display: 'flex', alignItems: 'center', gap: '6px', cursor: 'pointer' }}>
                    <input
                      type="checkbox"
                      checked={newExpense.requireApproval}
                      onChange={(e) => setNewExpense({ ...newExpense, requireApproval: e.target.checked })}
                    />
                    <span>Submit for Manager Approval</span>
                  </label>
                </div>
              </div>
            )}
          </div>

          <SplitCalculator
            members={event.members && event.members.length > 0 ? event.members : allUsers}
            totalAmount={newExpense.amount}
            onChange={(calculated) => setSplitData(calculated)}
          />
          {splitData.error && (
            <div style={{ fontSize: '12px', color: '#DC2626', marginTop: '6px' }}>
              ⚠️ {splitData.error}
            </div>
          )}
        </form>
      </Modal>

      {/* Receipt Attachments Modal */}
      <ReceiptAttachmentsModal
        isOpen={!!receiptsExpense}
        onClose={() => setReceiptsExpense(null)}
        expense={receiptsExpense}
        onUpdated={loadEventDetails}
      />

      {/* Reject Expense Reason Modal */}
      <Modal
        isOpen={!!rejectTarget}
        onClose={() => !isProcessingApproval && setRejectTarget(null)}
        title={`Reject Expense #${rejectTarget?.id}`}
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setRejectTarget(null)} disabled={isProcessingApproval}>
              Cancel
            </button>
            <button type="button" className="btn btn-danger" onClick={handleRejectExpense} disabled={isProcessingApproval}>
              {isProcessingApproval ? 'Rejecting...' : 'Confirm Rejection'}
            </button>
          </>
        }
      >
        <form onSubmit={handleRejectExpense}>
          <div className="form-group">
            <label className="form-label">Rejection Reason <span className="req">*</span></label>
            <textarea
              rows={3}
              className="form-control"
              placeholder="Explain why this expense claim is being rejected (e.g. missing GST invoice or out-of-policy item)..."
              value={rejectionReason}
              onChange={(e) => setRejectionReason(e.target.value)}
              autoFocus
            />
          </div>
        </form>
      </Modal>

      {/* UPI Deep-Link QR Payment Modal (Phase 10) */}
      <Modal
        isOpen={!!upiQrTarget}
        onClose={() => setUpiQrTarget(null)}
        title="Scan & Pay via UPI"
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setUpiQrTarget(null)}>
              Close
            </button>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => {
                const target = upiQrTarget;
                setUpiQrTarget(null);
                handleOpenSettleFromSuggestion(target);
              }}
            >
              Mark as Paid / Record Settlement
            </button>
          </>
        }
      >
        {upiQrTarget && (
          <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', textAlign: 'center', gap: '14px', padding: '10px 0' }}>
            <div style={{ padding: '16px', backgroundColor: '#FFFFFF', border: '1px solid var(--border-color)', borderRadius: '12px', boxShadow: 'var(--shadow-sm)' }}>
              <QRCodeSVG value={upiQrTarget.upiDeepLink} size={190} level="M" />
            </div>
            <div>
              <div style={{ fontSize: '18px', fontWeight: 800, color: 'var(--primary)' }}>
                {formatCurrency(upiQrTarget.amount)}
              </div>
              <div style={{ fontSize: '14px', fontWeight: 600, marginTop: '4px' }}>
                {upiQrTarget.payerName} &rarr; {upiQrTarget.payeeName}
              </div>
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '4px' }}>
                UPI ID: <strong>{upiQrTarget.payeeUpiId}</strong>
              </div>
            </div>

            <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap', justifyContent: 'center' }}>
              <a href={upiQrTarget.upiDeepLink} className="btn btn-primary btn-sm" style={{ gap: '6px' }}>
                <ShieldCheck size={14} /> Open in UPI App
              </a>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  navigator.clipboard?.writeText(upiQrTarget.payeeUpiId);
                  showFeedback('success', `Copied UPI ID: ${upiQrTarget.payeeUpiId}`);
                }}
                style={{ gap: '6px' }}
              >
                <Copy size={14} /> Copy UPI ID
              </button>
            </div>
          </div>
        )}
      </Modal>

      {/* Settle Up Modal */}
      <Modal
        isOpen={isSettleModalOpen}
        onClose={() => !isSubmittingSettle && setIsSettleModalOpen(false)}
        title="Record Debt Settlement"
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setIsSettleModalOpen(false)} disabled={isSubmittingSettle}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary" onClick={handleRecordSettlement} disabled={isSubmittingSettle}>
              {isSubmittingSettle ? 'Recording...' : 'Record Payment'}
            </button>
          </>
        }
      >
        <form onSubmit={handleRecordSettlement}>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
            <div className="form-group">
              <label className="form-label">Payer (Who Paid) <span className="req">*</span></label>
              <select className="form-control" value={settleForm.payerId} onChange={(e) => setSettleForm({ ...settleForm, payerId: e.target.value })}>
                <option value="">-- Select payer --</option>
                {(event.members && event.members.length > 0 ? event.members : allUsers).map((u) => (
                  <option key={u.id} value={u.id}>{u.name}</option>
                ))}
              </select>
            </div>

            <div className="form-group">
              <label className="form-label">Payee (Who Received) <span className="req">*</span></label>
              <select className="form-control" value={settleForm.payeeId} onChange={(e) => setSettleForm({ ...settleForm, payeeId: e.target.value })}>
                <option value="">-- Select payee --</option>
                {(event.members && event.members.length > 0 ? event.members : allUsers).map((u) => (
                  <option key={u.id} value={u.id}>{u.name}</option>
                ))}
              </select>
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
            <div className="form-group">
              <label className="form-label">Settled Amount (₹) <span className="req">*</span></label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                className="form-control"
                placeholder="0.00"
                value={settleForm.amount}
                onChange={(e) => setSettleForm({ ...settleForm, amount: e.target.value })}
              />
            </div>

            <div className="form-group">
              <label className="form-label">Payment Method <span className="req">*</span></label>
              <select className="form-control" value={settleForm.paymentMethod} onChange={(e) => setSettleForm({ ...settleForm, paymentMethod: e.target.value })}>
                <option value="UPI">UPI (Google Pay, PhonePe, Paytm)</option>
                <option value="CASH">Cash in Hand</option>
                <option value="BANK_TRANSFER">Bank IMPS / NEFT</option>
                <option value="OTHER">Other</option>
              </select>
            </div>
          </div>

          <div className="form-group">
            <label className="form-label">Transaction Reference Code (Optional)</label>
            <input
              type="text"
              className="form-control"
              placeholder="e.g. UPI-REF-12345678"
              value={settleForm.transactionRef}
              onChange={(e) => setSettleForm({ ...settleForm, transactionRef: e.target.value })}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Notes (Optional)</label>
            <input
              type="text"
              className="form-control"
              placeholder="e.g. Cleared dinner split"
              value={settleForm.notes}
              onChange={(e) => setSettleForm({ ...settleForm, notes: e.target.value })}
            />
          </div>
        </form>
      </Modal>
    </div>
  );
}
