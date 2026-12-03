import React, { useState, useEffect, useMemo, useCallback } from 'react';
import { useLocation } from 'react-router-dom';
import {
  Receipt,
  Plus,
  Search,
  Edit3,
  Trash2,
  AlertCircle,
  CheckCircle2,
  X,
  Paperclip,
  ThumbsUp,
  ThumbsDown,
  Sparkles,
  Repeat,
  Play,
  Pause
} from 'lucide-react';
import { expenseService } from '../services/expenseService';
import { eventService } from '../services/eventService';
import { userService } from '../services/userService';
import { authService } from '../services/authService';
import { organizationService } from '../services/organizationService';
import { recurringService } from '../services/recurringService';
import Modal from '../components/Modal';
import ConfirmDialog from '../components/ConfirmDialog';
import Loading from '../components/Loading';
import Badge from '../components/Badge';
import SplitCalculator from '../components/SplitCalculator';
import ReceiptAttachmentsModal from '../components/ReceiptAttachmentsModal';

const CATEGORIES = ['Food', 'Travel', 'Accommodation', 'Tech', 'Entertainment', 'Office', 'Other'];

export default function Expenses() {
  const location = useLocation();
  const currentUser = authService.getUser();
  const canApprove = currentUser?.role === 'ADMIN' || currentUser?.role === 'MANAGER';

  const [expenses, setExpenses] = useState([]);
  const [events, setEvents] = useState([]);
  const [users, setUsers] = useState([]);
  const [recurringExpenses, setRecurringExpenses] = useState([]);
  const [viewMode, setViewMode] = useState('expenses');
  const [currencyRates, setCurrencyRates] = useState({ baseCurrency: 'INR', toBaseRates: { INR: 1 } });
  const [scanningOcr, setScanningOcr] = useState(false);
  const [isRecurringModalOpen, setIsRecurringModalOpen] = useState(false);
  const [recurringForm, setRecurringForm] = useState(() => ({
    description: '',
    amount: '',
    currency: 'INR',
    category: 'Tech',
    frequency: 'MONTHLY',
    nextRunDate: new Date().toISOString().split('T')[0],
    vendorName: '',
    eventId: '',
    userId: '',
  }));
  const [loading, setLoading] = useState(true);

  // Filters
  const [searchTerm, setSearchTerm] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('');
  const [selectedEventId, setSelectedEventId] = useState('');
  const [selectedApproval, setSelectedApproval] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');

  // Modals state
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [isEditing, setIsEditing] = useState(false);
  const [editingId, setEditingId] = useState(null);

  const [formData, setFormData] = useState(() => ({
    description: '',
    amount: '',
    category: 'Food',
    expenseDate: new Date().toISOString().split('T')[0],
    eventId: '',
    userId: '',
    vendorName: '',
    gstin: '',
    invoiceNumber: '',
    isReimbursable: true,
    requireApproval: false,
    currency: 'INR',
  }));
  const [receiptFile, setReceiptFile] = useState(null);
  const [showBusinessOptions, setShowBusinessOptions] = useState(false);
  const [splitData, setSplitData] = useState({ splitType: 'EQUAL', splits: [], isValid: true, error: null });
  const [formErrors, setFormErrors] = useState({});
  const [isSubmitting, setIsSubmitting] = useState(false);

  // Receipts Modal
  const [receiptsExpense, setReceiptsExpense] = useState(null);

  // Approval Rejection Modal
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectionReason, setRejectionReason] = useState('');
  const [isProcessingApproval, setIsProcessingApproval] = useState(false);

  // Delete confirm state
  const [expenseToDelete, setExpenseToDelete] = useState(null);
  const [isDeleting, setIsDeleting] = useState(false);

  // Feedback notifications
  const [feedback, setFeedback] = useState(null);

  const loadAllData = async () => {
    try {
      setLoading(true);
      const [expensesData, eventsData, usersData, recurringData, orgData] = await Promise.all([
        expenseService.getAllExpenses(),
        eventService.getAllEvents(),
        userService.getAllUsers(),
        recurringService.getAll().catch(() => []),
        organizationService.getCurrentOrganization().catch(() => null),
      ]);
      const baseCurr = orgData?.baseCurrency || 'INR';
      const ratesData = await organizationService.getCurrencyRates(baseCurr).catch(() => ({
        baseCurrency: baseCurr,
        toBaseRates: { [baseCurr]: 1 },
      }));
      setExpenses(expensesData || []);
      setEvents(eventsData || []);
      setUsers(usersData || []);
      setRecurringExpenses(recurringData || []);
      setCurrencyRates(ratesData);
    } catch (err) {
      setFeedback({ type: 'danger', message: err.message || 'Failed to load expense records.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    const timer = setTimeout(() => {
      loadAllData();
    }, 0);
    return () => clearTimeout(timer);
  }, []);

  const showFeedback = (type, message) => {
    setFeedback({ type, message });
    setTimeout(() => setFeedback(null), 4500);
  };

  const formatCurrency = (val, curr = currencyRates.baseCurrency || 'INR') => {
    return new Intl.NumberFormat('en-IN', {
      style: 'currency',
      currency: curr || 'INR',
      maximumFractionDigits: 2,
    }).format(val || 0);
  };

  const isCorporateEvent = useCallback((eventIdVal) => {
    const ev = events.find((e) => String(e.id) === String(eventIdVal));
    return ['TEAM_PROJECT', 'OFFSITE', 'DEPARTMENT'].includes(ev?.eventType || 'TEAM_PROJECT');
  }, [events]);

  const openAddModal = useCallback(() => {
    setIsEditing(false);
    setEditingId(null);
    setReceiptFile(null);
    const defaultEvId = events[0]?.id || '';
    setShowBusinessOptions(isCorporateEvent(defaultEvId));
    setFormData({
      description: '',
      amount: '',
      category: 'Food',
      expenseDate: new Date().toISOString().split('T')[0],
      eventId: defaultEvId,
      userId: users[0]?.id || '',
      vendorName: '',
      gstin: '',
      invoiceNumber: '',
      isReimbursable: true,
      requireApproval: false,
      currency: currencyRates.baseCurrency || 'INR',
    });
    setFormErrors({});
    setIsModalOpen(true);
  }, [events, users, isCorporateEvent, currencyRates.baseCurrency]);

  useEffect(() => {
    if (!location.state?.openCreateModal || loading || events.length === 0) return undefined;
    const timer = setTimeout(() => {
      openAddModal();
    }, 0);
    return () => clearTimeout(timer);
  }, [location.state, loading, events.length, openAddModal]);

  const openEditModal = (expense) => {
    setIsEditing(true);
    setEditingId(expense.id);
    setReceiptFile(null);
    setShowBusinessOptions(
      isCorporateEvent(expense.event?.id) || !!(expense.vendorName || expense.gstin || expense.invoiceNumber)
    );
    setFormData({
      description: expense.description || '',
      amount: expense.originalAmount || expense.amount || '',
      category: expense.category || 'Food',
      expenseDate: expense.expenseDate || new Date().toISOString().split('T')[0],
      eventId: expense.event?.id || '',
      userId: expense.paidBy?.id || '',
      vendorName: expense.vendorName || '',
      gstin: expense.gstin || '',
      invoiceNumber: expense.invoiceNumber || '',
      isReimbursable: expense.isReimbursable !== false,
      requireApproval: expense.approvalStatus === 'PENDING',
      currency: expense.currency || currencyRates.baseCurrency || 'INR',
    });
    setFormErrors({});
    setIsModalOpen(true);
  };

  const validateForm = () => {
    const errors = {};
    if (!formData.description.trim()) errors.description = 'Description is required';
    if (!formData.amount || Number(formData.amount) <= 0) errors.amount = 'Amount must be greater than zero';
    if (!formData.category.trim()) errors.category = 'Category is required';
    if (!formData.expenseDate) errors.expenseDate = 'Date is required';
    if (!formData.eventId) errors.eventId = 'Event must be selected';
    if (!formData.userId) errors.userId = 'Paying member must be selected';
    setFormErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!validateForm()) return;
    if (!splitData.isValid) {
      showFeedback('danger', splitData.error || 'Please correct the split allocations.');
      return;
    }

    const payload = {
      description: formData.description.trim(),
      amount: Number(formData.amount),
      category: formData.category,
      expenseDate: formData.expenseDate,
      eventId: Number(formData.eventId),
      userId: Number(formData.userId),
      splitType: splitData.splitType,
      splits: splitData.splits,
      vendorName: formData.vendorName.trim() || null,
      gstin: formData.gstin.trim() || null,
      invoiceNumber: formData.invoiceNumber.trim() || null,
      isReimbursable: formData.isReimbursable,
      requireApproval: formData.requireApproval,
      currency: formData.currency || currencyRates.baseCurrency || 'INR',
    };

    try {
      setIsSubmitting(true);
      let saved;
      if (isEditing) {
        saved = await expenseService.updateExpense(editingId, payload);
        showFeedback('success', `Expense #${editingId} updated successfully.`);
      } else {
        saved = await expenseService.createExpense(payload);
        showFeedback('success', `Expense "${payload.description}" recorded successfully.`);
      }

      if (receiptFile && saved?.id) {
        await expenseService.uploadAttachment(saved.id, receiptFile);
      }

      setIsModalOpen(false);
      await loadAllData();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to save expense record.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleDeleteExpense = async () => {
    if (!expenseToDelete) return;
    try {
      setIsDeleting(true);
      await expenseService.deleteExpense(expenseToDelete.id);
      showFeedback('success', `Expense #${expenseToDelete.id} deleted.`);
      setExpenseToDelete(null);
      await loadAllData();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to delete expense record.');
    } finally {
      setIsDeleting(false);
    }
  };

  const handleApproveExpense = async (expId) => {
    try {
      setIsProcessingApproval(true);
      await expenseService.updateApprovalStatus(expId, { status: 'APPROVED', rejectionReason: null });
      showFeedback('success', `Expense #${expId} approved.`);
      await loadAllData();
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
      await loadAllData();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to reject expense.');
    } finally {
      setIsProcessingApproval(false);
    }
  };

  const handleScanReceiptOcr = async (file) => {
    if (!file) return;
    if (file.type !== 'text/plain') {
      setReceiptFile(file);
    }
    try {
      setScanningOcr(true);
      const parsed = await expenseService.parseReceiptOcr(file);
      if (parsed) {
        setShowBusinessOptions(true);
        setFormData((prev) => ({
          ...prev,
          description: prev.description || (parsed.vendorName ? `${parsed.vendorName} Receipt` : prev.description),
          amount: parsed.amount != null ? String(parsed.amount) : prev.amount,
          currency: parsed.currency || prev.currency,
          category: parsed.suggestedCategory && CATEGORIES.includes(parsed.suggestedCategory) ? parsed.suggestedCategory : prev.category,
          expenseDate: parsed.expenseDate || prev.expenseDate,
          vendorName: parsed.vendorName || prev.vendorName,
          gstin: parsed.gstin || prev.gstin,
          invoiceNumber: parsed.invoiceNumber || prev.invoiceNumber,
        }));
        showFeedback('success', `OCR parsed receipt (${parsed.engine}). Review extracted fields before saving.`);
      }
    } catch (err) {
      showFeedback('danger', err.message || 'Receipt OCR scan failed.');
    } finally {
      setScanningOcr(false);
    }
  };

  const handleCreateRecurring = async (e) => {
    e.preventDefault();
    if (!recurringForm.description.trim() || !recurringForm.amount || !recurringForm.eventId || !recurringForm.userId) {
      showFeedback('danger', 'Fill description, amount, event, and paying member.');
      return;
    }
    try {
      setIsSubmitting(true);
      await recurringService.create({
        description: recurringForm.description.trim(),
        amount: Number(recurringForm.amount),
        currency: recurringForm.currency || currencyRates.baseCurrency || 'INR',
        category: recurringForm.category,
        frequency: recurringForm.frequency,
        nextRunDate: recurringForm.nextRunDate,
        vendorName: recurringForm.vendorName.trim() || null,
        eventId: Number(recurringForm.eventId),
        userId: Number(recurringForm.userId),
      });
      setIsRecurringModalOpen(false);
      showFeedback('success', `Scheduled ${recurringForm.frequency.toLowerCase()} recurring expense.`);
      await loadAllData();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to schedule recurring expense.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const baseCurr = currencyRates.baseCurrency || 'INR';
  const activeFxRate = Number(currencyRates.toBaseRates?.[formData.currency || baseCurr] || 1);
  const convertedPreviewAmount = (Number(formData.amount) || 0) * activeFxRate;

  const filteredExpenses = useMemo(() => {
    return expenses.filter((item) => {
      if (searchTerm.trim()) {
        const term = searchTerm.toLowerCase();
        const descMatch = item.description?.toLowerCase().includes(term);
        const idMatch = String(item.id).includes(term);
        const userMatch = item.paidBy?.name?.toLowerCase().includes(term);
        const eventMatch = item.event?.eventName?.toLowerCase().includes(term);
        const vendorMatch = item.vendorName?.toLowerCase().includes(term);
        const gstinMatch = item.gstin?.toLowerCase().includes(term);
        if (!descMatch && !idMatch && !userMatch && !eventMatch && !vendorMatch && !gstinMatch) return false;
      }

      if (selectedCategory && item.category !== selectedCategory) return false;
      if (selectedEventId && String(item.event?.id) !== String(selectedEventId)) return false;
      if (selectedApproval && (item.approvalStatus || 'APPROVED') !== selectedApproval) return false;
      if (startDate && item.expenseDate && item.expenseDate < startDate) return false;
      if (endDate && item.expenseDate && item.expenseDate > endDate) return false;

      return true;
    });
  }, [expenses, searchTerm, selectedCategory, selectedEventId, selectedApproval, startDate, endDate]);

  const totalFilteredAmount = useMemo(() => {
    return filteredExpenses
      .filter((item) => item.approvalStatus !== 'REJECTED')
      .reduce((sum, item) => sum + (Number(item.amount) || 0), 0);
  }, [filteredExpenses]);

  return (
    <div>
      {/* Header */}
      <div className="page-header">
        <div className="page-header-left">
          <h1>Expense Management</h1>
          <p>Track expenses, flexible splits, GST invoices, receipt uploads, and approval status</p>
        </div>

        <div className="page-actions" style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => setViewMode(viewMode === 'expenses' ? 'recurring' : 'expenses')}
          >
            <Repeat size={16} />
            <span>{viewMode === 'expenses' ? `Recurring (${recurringExpenses.length})` : 'Back to Expenses'}</span>
          </button>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={events.length === 0 || users.length === 0}
            onClick={() => {
              setRecurringForm({
                description: '',
                amount: '',
                currency: baseCurr,
                category: 'Tech',
                frequency: 'MONTHLY',
                nextRunDate: new Date().toISOString().split('T')[0],
                vendorName: '',
                eventId: events[0]?.id || '',
                userId: users[0]?.id || '',
              });
              setIsRecurringModalOpen(true);
            }}
          >
            <Plus size={16} />
            <span>Schedule Recurring</span>
          </button>
          <button
            className="btn btn-primary"
            onClick={openAddModal}
            disabled={events.length === 0 || users.length === 0}
          >
            <Plus size={18} />
            <span>Record Expense</span>
          </button>
        </div>
      </div>

      {(events.length === 0 || users.length === 0) && !loading && (
        <div className="alert alert-danger">
          <AlertCircle size={20} />
          <div>
            <strong>Prerequisite Required:</strong> Create at least one team member in{' '}
            <a href="#/users" style={{ textDecoration: 'underline', fontWeight: 600 }}>Users</a> and one event in{' '}
            <a href="#/events" style={{ textDecoration: 'underline', fontWeight: 600 }}>Events</a> before adding expenses.
          </div>
        </div>
      )}

      {feedback && (
        <div className={`alert alert-${feedback.type}`}>
          {feedback.type === 'danger' ? <AlertCircle size={20} /> : <CheckCircle2 size={20} />}
          <div style={{ flex: 1 }}>{feedback.message}</div>
          <button onClick={() => setFeedback(null)} style={{ color: 'inherit' }}>
            <X size={16} />
          </button>
        </div>
      )}

      {/* Filter Toolbar */}
      <div className="card" style={{ padding: '18px 24px', marginBottom: '24px' }}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px', alignItems: 'center', justifyContent: 'space-between' }}>
            <div className="search-input-wrapper" style={{ flex: 1, minWidth: '220px' }}>
              <Search size={16} className="search-icon" />
              <input
                type="text"
                className="search-input"
                placeholder="Search description, vendor, GSTIN, member, or event..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
              />
            </div>

            <select className="select-filter" value={selectedCategory} onChange={(e) => setSelectedCategory(e.target.value)}>
              <option value="">All Categories</option>
              {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>

            <select className="select-filter" value={selectedEventId} onChange={(e) => setSelectedEventId(e.target.value)}>
              <option value="">All Events</option>
              {events.map((ev) => <option key={ev.id} value={ev.id}>{ev.eventName}</option>)}
            </select>

            <select className="select-filter" value={selectedApproval} onChange={(e) => setSelectedApproval(e.target.value)}>
              <option value="">All Approvals</option>
              <option value="APPROVED">Approved</option>
              <option value="PENDING">Pending Approval</option>
              <option value="REJECTED">Rejected</option>
            </select>

            {(searchTerm || selectedCategory || selectedEventId || selectedApproval || startDate || endDate) && (
              <button
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  setSearchTerm('');
                  setSelectedCategory('');
                  setSelectedEventId('');
                  setSelectedApproval('');
                  setStartDate('');
                  setEndDate('');
                }}
              >
                Reset
              </button>
            )}
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap', fontSize: '13px', color: 'var(--text-secondary)' }}>
            <span style={{ fontWeight: 600 }}>Date Range:</span>
            <input type="date" className="select-filter" style={{ padding: '6px 10px' }} value={startDate} onChange={(e) => setStartDate(e.target.value)} />
            <span>to</span>
            <input type="date" className="select-filter" style={{ padding: '6px 10px' }} value={endDate} onChange={(e) => setEndDate(e.target.value)} />

            <div style={{ marginLeft: 'auto', fontWeight: 600, color: 'var(--text-primary)' }}>
              Active Total: <span style={{ color: 'var(--success)', fontSize: '16px', fontWeight: 800 }}>{formatCurrency(totalFilteredAmount)}</span>{' '}
              <span style={{ color: 'var(--text-secondary)', fontWeight: 400 }}>({filteredExpenses.length} items)</span>
            </div>
          </div>
        </div>
      </div>

      {/* Expenses Table or Recurring Schedules */}
      {loading ? (
        <Loading message="Loading expenses..." />
      ) : viewMode === 'recurring' ? (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Recurring Team Expenses & Subscriptions</h3>
              <p className="card-subtitle">Automated schedules generate expenses on next due date (@Scheduled cron)</p>
            </div>
          </div>
          {recurringExpenses.length > 0 ? (
            <div className="table-container" style={{ border: 'none', boxShadow: 'none' }}>
              <table className="custom-table">
                <thead>
                  <tr>
                    <th>Description</th>
                    <th>Event</th>
                    <th>Paid By</th>
                    <th>Frequency</th>
                    <th>Next Due</th>
                    <th>Status</th>
                    <th style={{ textAlign: 'right' }}>Amount</th>
                    <th style={{ textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {recurringExpenses.map((rec) => (
                    <tr key={rec.id}>
                      <td>
                        <div style={{ fontWeight: 600 }}>{rec.description}</div>
                        <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>{rec.category}{rec.vendorName ? ` • ${rec.vendorName}` : ''}</div>
                      </td>
                      <td>{rec.event?.eventName || '—'}</td>
                      <td>{rec.paidBy?.name || '—'}</td>
                      <td><span className="badge badge-primary">{rec.frequency}</span></td>
                      <td>{rec.nextRunDate}</td>
                      <td>
                        <span className={`badge ${rec.active ? 'badge-success' : 'badge-warning'}`}>
                          {rec.active ? 'ACTIVE' : 'PAUSED'}
                        </span>
                      </td>
                      <td style={{ textAlign: 'right', fontWeight: 700 }}>{rec.amount} {rec.currency}</td>
                      <td style={{ textAlign: 'right' }}>
                        <div style={{ display: 'inline-flex', gap: '6px' }}>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            title="Run Occurrence Now"
                            onClick={async () => {
                              try {
                                await recurringService.runNow(rec.id);
                                showFeedback('success', `Generated expense from "${rec.description}".`);
                                await loadAllData();
                              } catch (err) {
                                showFeedback('danger', err.message || 'Failed to execute recurring expense.');
                              }
                            }}
                          >
                            <Play size={13} />
                            <span>Run</span>
                          </button>
                          <button
                            type="button"
                            className="btn-icon"
                            title={rec.active ? 'Pause schedule' : 'Resume schedule'}
                            onClick={async () => {
                              await recurringService.toggle(rec.id);
                              await loadAllData();
                            }}
                          >
                            {rec.active ? <Pause size={14} /> : <Play size={14} />}
                          </button>
                          <button
                            type="button"
                            className="btn-icon danger"
                            title="Delete Schedule"
                            onClick={async () => {
                              await recurringService.remove(rec.id);
                              await loadAllData();
                            }}
                          >
                            <Trash2 size={14} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : (
            <div className="empty-state">
              <div className="empty-icon"><Repeat size={28} /></div>
              <h3 className="empty-title">No recurring expenses scheduled</h3>
              <p className="empty-desc">Automate recurring SaaS, cloud hosting, or rent bills on a daily, weekly, monthly, or yearly cadence.</p>
            </div>
          )}
        </div>
      ) : filteredExpenses.length > 0 ? (
        <div className="table-container">
          <table className="custom-table">
            <thead>
              <tr>
                <th style={{ width: '60px' }}>ID</th>
                <th>Description & Vendor</th>
                <th>Category</th>
                <th>Event</th>
                <th>Paid By</th>
                <th>Split</th>
                <th>Approval</th>
                <th>Receipts</th>
                <th>Date</th>
                <th style={{ textAlign: 'right' }}>Amount</th>
                <th style={{ width: '90px', textAlign: 'center' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredExpenses.map((exp) => {
                const approval = exp.approvalStatus || 'APPROVED';
                return (
                  <tr key={exp.id} style={{ opacity: approval === 'REJECTED' ? 0.65 : 1 }}>
                    <td style={{ fontWeight: 600, color: 'var(--text-secondary)' }}>#{exp.id}</td>
                    <td>
                      <div style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{exp.description}</div>
                      {(exp.vendorName || exp.gstin) && (
                        <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                          {exp.vendorName} {exp.gstin ? `• GST: ${exp.gstin}` : ''}
                        </div>
                      )}
                    </td>
                    <td><Badge category={exp.category} /></td>
                    <td>
                      {exp.event ? (
                        <span className="badge badge-primary" style={{ fontWeight: 500 }}>{exp.event.eventName}</span>
                      ) : '—'}
                    </td>
                    <td>
                      <span style={{ fontSize: '13px', fontWeight: 500 }}>{exp.paidBy?.name || 'Unknown'}</span>
                    </td>
                    <td>
                      <span style={{
                        fontSize: '10px',
                        fontWeight: 700,
                        padding: '2px 6px',
                        borderRadius: '4px',
                        backgroundColor: exp.splitType === 'PERCENTAGE' ? '#EDE9FE' : exp.splitType === 'EXACT' ? '#FEF3C7' : '#E0E7FF',
                        color: exp.splitType === 'PERCENTAGE' ? '#6D28D9' : exp.splitType === 'EXACT' ? '#B45309' : '#3730A3',
                      }}>
                        {exp.splitType || 'EQUAL'}
                      </span>
                    </td>
                    <td>
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                        <span style={{
                          fontSize: '10px',
                          fontWeight: 700,
                          padding: '2px 7px',
                          borderRadius: '10px',
                          width: 'fit-content',
                          backgroundColor: approval === 'APPROVED' ? '#DCFCE7' : approval === 'REJECTED' ? '#FEE2E2' : '#FEF3C7',
                          color: approval === 'APPROVED' ? '#16A34A' : approval === 'REJECTED' ? '#DC2626' : '#B45309',
                        }}>
                          {approval}
                        </span>
                        {canApprove && approval === 'PENDING' && (
                          <div style={{ display: 'flex', gap: '4px' }}>
                            <button
                              type="button"
                              className="btn btn-sm"
                              disabled={isProcessingApproval}
                              onClick={() => handleApproveExpense(exp.id)}
                              title="Approve Expense"
                              style={{ padding: '2px 6px', fontSize: '10px', backgroundColor: '#16A34A', color: '#FFF' }}
                            >
                              <ThumbsUp size={10} />
                            </button>
                            <button
                              type="button"
                              className="btn btn-sm"
                              disabled={isProcessingApproval}
                              onClick={() => {
                                setRejectTarget(exp);
                                setRejectionReason('');
                              }}
                              title="Reject Expense"
                              style={{ padding: '2px 6px', fontSize: '10px', backgroundColor: '#DC2626', color: '#FFF' }}
                            >
                              <ThumbsDown size={10} />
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
                        style={{ gap: '4px', padding: '3px 8px', fontSize: '11px' }}
                      >
                        <Paperclip size={12} />
                        <span>{exp.attachments?.length || 0}</span>
                      </button>
                    </td>
                    <td style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>{exp.expenseDate}</td>
                    <td style={{ textAlign: 'right', fontWeight: 700, fontSize: '15px', color: 'var(--text-primary)' }}>
                      <div>{formatCurrency(exp.amount)}</div>
                      {exp.currency && exp.currency !== baseCurr && exp.originalAmount != null && (
                        <div style={{ fontSize: '11px', fontWeight: 500, color: 'var(--text-secondary)' }}>
                          ({exp.originalAmount} {exp.currency})
                        </div>
                      )}
                    </td>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '6px' }}>
                        <button className="btn-icon" title="Edit Expense" onClick={() => openEditModal(exp)}>
                          <Edit3 size={15} />
                        </button>
                        <button className="btn-icon danger" title="Delete Expense" onClick={() => setExpenseToDelete(exp)}>
                          <Trash2 size={15} />
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      ) : (
        <div className="card">
          <div className="empty-state">
            <div className="empty-icon"><Receipt size={30} /></div>
            <h3 className="empty-title">{expenses.length === 0 ? 'No expenses recorded yet' : 'No matching expenses'}</h3>
            <p className="empty-desc">
              {expenses.length === 0 ? 'Keep track of all food, travel, and logistics bills for your events.' : 'Try adjusting your search or filter criteria.'}
            </p>
            {expenses.length === 0 && events.length > 0 && users.length > 0 && (
              <button className="btn btn-primary" onClick={openAddModal}>
                <Plus size={16} />
                <span>Record First Expense</span>
              </button>
            )}
          </div>
        </div>
      )}

      {/* Add / Edit Expense Modal */}
      <Modal
        isOpen={isModalOpen}
        onClose={() => !isSubmitting && setIsModalOpen(false)}
        title={isEditing ? `Edit Expense #${editingId}` : 'Record New Expense'}
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setIsModalOpen(false)} disabled={isSubmitting}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary" onClick={handleSubmit} disabled={isSubmitting}>
              {isSubmitting ? 'Saving...' : isEditing ? 'Update Expense' : 'Save Expense'}
            </button>
          </>
        }
      >
        <form onSubmit={handleSubmit}>
          {/* Receipt OCR Auto-Fill Bar */}
          {!isEditing && (
            <div style={{
              marginBottom: '14px',
              padding: '10px 12px',
              backgroundColor: '#EEF2FF',
              border: '1px dashed #818CF8',
              borderRadius: '8px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '10px',
              flexWrap: 'wrap',
            }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '12px', color: 'var(--primary)', fontWeight: 600 }}>
                <Sparkles size={15} />
                <span>{scanningOcr ? 'Scanning receipt with OCR...' : 'Auto-fill fields from Receipt (PDF, PNG, JPG, TXT)'}</span>
              </div>
              <label className="btn btn-secondary btn-sm" style={{ cursor: 'pointer', margin: 0 }}>
                <span>{scanningOcr ? 'Parsing...' : 'Scan Receipt'}</span>
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp,image/gif,application/pdf,text/plain"
                  disabled={scanningOcr}
                  onChange={(e) => handleScanReceiptOcr(e.target.files?.[0] || null)}
                  style={{ display: 'none' }}
                />
              </label>
            </div>
          )}

          <div className="form-group">
            <label className="form-label">Description <span className="req">*</span></label>
            <input
              type="text"
              className={`form-control ${formErrors.description ? 'error' : ''}`}
              placeholder="e.g. Flight tickets to Mumbai / Team dinner"
              value={formData.description}
              onChange={(e) => {
                setFormData({ ...formData, description: e.target.value });
                if (formErrors.description) setFormErrors({ ...formErrors, description: null });
              }}
              autoFocus
            />
            {formErrors.description && <div className="form-error">{formErrors.description}</div>}
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Amount & Currency <span className="req">*</span></label>
              <div style={{ display: 'flex', gap: '8px' }}>
                <select
                  className="form-control"
                  style={{ width: '96px', flexShrink: 0 }}
                  value={formData.currency || baseCurr}
                  onChange={(e) => setFormData({ ...formData, currency: e.target.value })}
                >
                  {Object.keys(currencyRates.toBaseRates || { [baseCurr]: 1 }).map((curr) => (
                    <option key={curr} value={curr}>{curr}</option>
                  ))}
                </select>
                <input
                  type="number"
                  step="0.01"
                  min="0.01"
                  className={`form-control ${formErrors.amount ? 'error' : ''}`}
                  placeholder="0.00"
                  value={formData.amount}
                  onChange={(e) => {
                    setFormData({ ...formData, amount: e.target.value });
                    if (formErrors.amount) setFormErrors({ ...formErrors, amount: null });
                  }}
                />
              </div>
              {(formData.currency || baseCurr) !== baseCurr && Number(formData.amount) > 0 && (
                <div style={{ fontSize: '11px', color: 'var(--primary)', marginTop: '4px' }}>
                  Normalized to {baseCurr}: <strong>{formatCurrency(convertedPreviewAmount, baseCurr)}</strong> (FX: {activeFxRate})
                </div>
              )}
              {formErrors.amount && <div className="form-error">{formErrors.amount}</div>}
            </div>

            <div className="form-group">
              <label className="form-label">Category <span className="req">*</span></label>
              <select className="form-control" value={formData.category} onChange={(e) => setFormData({ ...formData, category: e.target.value })}>
                {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
              </select>
            </div>
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Event <span className="req">*</span></label>
              <select
                className={`form-control ${formErrors.eventId ? 'error' : ''}`}
                value={formData.eventId}
                onChange={(e) => {
                  const nextEvId = e.target.value;
                  setFormData({ ...formData, eventId: nextEvId });
                  setShowBusinessOptions(isCorporateEvent(nextEvId));
                  if (formErrors.eventId) setFormErrors({ ...formErrors, eventId: null });
                }}
              >
                <option value="">-- Choose Event --</option>
                {events.map((ev) => <option key={ev.id} value={ev.id}>{ev.eventName} ({ev.location})</option>)}
              </select>
              {formErrors.eventId && <div className="form-error">{formErrors.eventId}</div>}
            </div>

            <div className="form-group">
              <label className="form-label">Paid By <span className="req">*</span></label>
              <select
                className={`form-control ${formErrors.userId ? 'error' : ''}`}
                value={formData.userId}
                onChange={(e) => {
                  setFormData({ ...formData, userId: e.target.value });
                  if (formErrors.userId) setFormErrors({ ...formErrors, userId: null });
                }}
              >
                <option value="">-- Select Member --</option>
                {users.map((u) => <option key={u.id} value={u.id}>{u.name} ({u.email})</option>)}
              </select>
              {formErrors.userId && <div className="form-error">{formErrors.userId}</div>}
            </div>
          </div>

          <div className="form-group">
            <label className="form-label">Expense Date <span className="req">*</span></label>
            <input
              type="date"
              className={`form-control ${formErrors.expenseDate ? 'error' : ''}`}
              value={formData.expenseDate}
              onChange={(e) => setFormData({ ...formData, expenseDate: e.target.value })}
            />
            {formErrors.expenseDate && <div className="form-error">{formErrors.expenseDate}</div>}
          </div>

          {/* Context-Aware Tax / GSTIN / Approval & Receipt Section */}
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
                    value={formData.vendorName}
                    onChange={(e) => setFormData({ ...formData, vendorName: e.target.value })}
                    style={{ fontSize: '12px', padding: '7px 10px' }}
                  />
                  <input
                    type="text"
                    className="form-control"
                    placeholder="GSTIN (15-char)"
                    value={formData.gstin}
                    onChange={(e) => setFormData({ ...formData, gstin: e.target.value.toUpperCase() })}
                    style={{ fontSize: '12px', padding: '7px 10px' }}
                  />
                  <input
                    type="text"
                    className="form-control"
                    placeholder="Invoice #"
                    value={formData.invoiceNumber}
                    onChange={(e) => setFormData({ ...formData, invoiceNumber: e.target.value })}
                    style={{ fontSize: '12px', padding: '7px 10px' }}
                  />
                </div>

                <div style={{ display: 'flex', gap: '14px', flexWrap: 'wrap', alignItems: 'center', fontSize: '12px' }}>
                  <label style={{ display: 'flex', alignItems: 'center', gap: '6px', cursor: 'pointer' }}>
                    <input
                      type="checkbox"
                      checked={formData.isReimbursable}
                      onChange={(e) => setFormData({ ...formData, isReimbursable: e.target.checked })}
                    />
                    <span>Reimbursable</span>
                  </label>

                  {!isEditing && (
                    <label style={{ display: 'flex', alignItems: 'center', gap: '6px', cursor: 'pointer' }}>
                      <input
                        type="checkbox"
                        checked={formData.requireApproval}
                        onChange={(e) => setFormData({ ...formData, requireApproval: e.target.checked })}
                      />
                      <span>Submit for Manager Approval</span>
                    </label>
                  )}
                </div>
              </div>
            )}
          </div>

          {formData.eventId && (
            <SplitCalculator
              members={(() => {
                const selectedEv = events.find((ev) => String(ev.id) === String(formData.eventId));
                return selectedEv?.members && selectedEv.members.length > 0 ? selectedEv.members : users;
              })()}
              totalAmount={convertedPreviewAmount}
              onChange={(calculated) => setSplitData(calculated)}
            />
          )}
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
        onUpdated={loadAllData}
      />

      {/* Reject Reason Modal */}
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
              placeholder="Explain why this expense claim is rejected..."
              value={rejectionReason}
              onChange={(e) => setRejectionReason(e.target.value)}
              autoFocus
            />
          </div>
        </form>
      </Modal>

      {/* Delete Expense Confirm */}
      <ConfirmDialog
        isOpen={!!expenseToDelete}
        onCancel={() => !isDeleting && setExpenseToDelete(null)}
        onConfirm={handleDeleteExpense}
        title="Delete Expense"
        message={`Are you sure you want to delete "${expenseToDelete?.description}"?`}
        confirmLabel="Delete"
        isDanger={true}
        isLoading={isDeleting}
      />

      {/* Schedule Recurring Expense Modal */}
      <Modal
        isOpen={isRecurringModalOpen}
        onClose={() => !isSubmitting && setIsRecurringModalOpen(false)}
        title="Schedule Recurring Team Expense"
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setIsRecurringModalOpen(false)} disabled={isSubmitting}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary" onClick={handleCreateRecurring} disabled={isSubmitting}>
              {isSubmitting ? 'Scheduling...' : 'Create Schedule'}
            </button>
          </>
        }
      >
        <form onSubmit={handleCreateRecurring}>
          <div className="form-group">
            <label className="form-label">Description <span className="req">*</span></label>
            <input
              type="text"
              className="form-control"
              placeholder="e.g. AWS Cloud Hosting / Office Rent"
              value={recurringForm.description}
              onChange={(e) => setRecurringForm({ ...recurringForm, description: e.target.value })}
            />
          </div>
          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Amount & Currency <span className="req">*</span></label>
              <div style={{ display: 'flex', gap: '8px' }}>
                <select
                  className="form-control"
                  style={{ width: '96px', flexShrink: 0 }}
                  value={recurringForm.currency}
                  onChange={(e) => setRecurringForm({ ...recurringForm, currency: e.target.value })}
                >
                  {Object.keys(currencyRates.toBaseRates || { [baseCurr]: 1 }).map((curr) => (
                    <option key={curr} value={curr}>{curr}</option>
                  ))}
                </select>
                <input
                  type="number"
                  step="0.01"
                  min="0.01"
                  className="form-control"
                  value={recurringForm.amount}
                  onChange={(e) => setRecurringForm({ ...recurringForm, amount: e.target.value })}
                />
              </div>
            </div>
            <div className="form-group">
              <label className="form-label">Frequency <span className="req">*</span></label>
              <select
                className="form-control"
                value={recurringForm.frequency}
                onChange={(e) => setRecurringForm({ ...recurringForm, frequency: e.target.value })}
              >
                <option value="DAILY">Daily</option>
                <option value="WEEKLY">Weekly</option>
                <option value="MONTHLY">Monthly</option>
                <option value="YEARLY">Yearly</option>
              </select>
            </div>
          </div>
          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Event <span className="req">*</span></label>
              <select
                className="form-control"
                value={recurringForm.eventId}
                onChange={(e) => setRecurringForm({ ...recurringForm, eventId: e.target.value })}
              >
                <option value="">-- Choose Event --</option>
                {events.map((ev) => <option key={ev.id} value={ev.id}>{ev.eventName}</option>)}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label">Paid By <span className="req">*</span></label>
              <select
                className="form-control"
                value={recurringForm.userId}
                onChange={(e) => setRecurringForm({ ...recurringForm, userId: e.target.value })}
              >
                <option value="">-- Select Member --</option>
                {users.map((u) => <option key={u.id} value={u.id}>{u.name}</option>)}
              </select>
            </div>
          </div>
          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Category</label>
              <select
                className="form-control"
                value={recurringForm.category}
                onChange={(e) => setRecurringForm({ ...recurringForm, category: e.target.value })}
              >
                {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label">Next Due Date</label>
              <input
                type="date"
                className="form-control"
                value={recurringForm.nextRunDate}
                onChange={(e) => setRecurringForm({ ...recurringForm, nextRunDate: e.target.value })}
              />
            </div>
          </div>
        </form>
      </Modal>
    </div>
  );
}
