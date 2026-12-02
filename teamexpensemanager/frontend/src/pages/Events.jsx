import React, { useState, useEffect, useMemo } from 'react';
import {
  Calendar,
  MapPin,
  Users as UsersIcon,
  Plus,
  Search,
  ArrowRight,
  LayoutGrid,
  List,
  AlertCircle,
  CheckCircle2,
  X,
  AlertTriangle,
  Mail,
  Check,
  Tag
} from 'lucide-react';
import { Link } from 'react-router-dom';
import { eventService } from '../services/eventService';
import { expenseService } from '../services/expenseService';
import Modal from '../components/Modal';
import Loading from '../components/Loading';

const EVENT_TYPES = [
  { value: 'TEAM_PROJECT', label: 'Team Project' },
  { value: 'TRIP', label: 'Group Trip / Tour' },
  { value: 'OFFSITE', label: 'Company Offsite' },
  { value: 'DINNER', label: 'Dinner / Social' },
  { value: 'HOUSEHOLD', label: 'Household / Roommates' },
  { value: 'DEPARTMENT', label: 'Department Budget' },
  { value: 'OTHER', label: 'Other' },
];

const EVENT_STATUSES = ['DRAFT', 'ACTIVE', 'COMPLETED', 'ARCHIVED'];

export default function Events() {
  const [events, setEvents] = useState([]);
  const [expenses, setExpenses] = useState([]);
  const [myInvitations, setMyInvitations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [viewMode, setViewMode] = useState('grid');

  // Create Event Modal State
  const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);
  const [newEvent, setNewEvent] = useState({
    eventName: '',
    location: '',
    description: '',
    eventType: 'TEAM_PROJECT',
    status: 'ACTIVE',
    startDate: '',
    endDate: '',
    budget: '',
  });
  const [formErrors, setFormErrors] = useState({});
  const [isSubmitting, setIsSubmitting] = useState(false);

  const [feedback, setFeedback] = useState(null);

  const loadData = async () => {
    try {
      setLoading(true);
      const [eventsData, expensesData, invitesData] = await Promise.all([
        eventService.getAllEvents(),
        expenseService.getAllExpenses(),
        eventService.getMyInvitations().catch(() => []),
      ]);
      setEvents(eventsData || []);
      setExpenses(expensesData || []);
      setMyInvitations((invitesData || []).filter((inv) => inv.status === 'PENDING'));
    } catch (err) {
      setFeedback({ type: 'danger', message: err.message || 'Failed to fetch events from server' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    const timer = setTimeout(() => {
      loadData();
    }, 0);
    return () => clearTimeout(timer);
  }, []);

  const showFeedback = (type, message) => {
    setFeedback({ type, message });
    setTimeout(() => setFeedback(null), 4500);
  };

  // Map non-rejected expenses to event IDs
  const eventExpenseMap = useMemo(() => {
    const map = {};
    expenses.forEach((item) => {
      if (item.approvalStatus === 'REJECTED') return;
      const eId = item.event?.id;
      if (eId) {
        map[eId] = (map[eId] || 0) + Number(item.amount);
      }
    });
    return map;
  }, [expenses]);

  const formatCurrency = (val) => {
    return new Intl.NumberFormat('en-IN', {
      style: 'currency',
      currency: 'INR',
      maximumFractionDigits: 2,
    }).format(val || 0);
  };

  const validateForm = () => {
    const errors = {};
    if (!newEvent.eventName.trim()) errors.eventName = 'Event name is required';
    if (!newEvent.location.trim()) errors.location = 'Location is required';
    if (newEvent.startDate && newEvent.endDate && newEvent.endDate < newEvent.startDate) {
      errors.endDate = 'End date cannot be earlier than start date';
    }
    if (newEvent.budget && Number(newEvent.budget) < 0) {
      errors.budget = 'Budget cannot be negative';
    }
    setFormErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleCreateEvent = async (e) => {
    e.preventDefault();
    if (!validateForm()) return;

    try {
      setIsSubmitting(true);
      await eventService.createEvent({
        eventName: newEvent.eventName.trim(),
        location: newEvent.location.trim(),
        description: newEvent.description.trim() || null,
        eventType: newEvent.eventType,
        status: newEvent.status,
        startDate: newEvent.startDate || null,
        endDate: newEvent.endDate || null,
        budget: newEvent.budget ? Number(newEvent.budget) : null,
      });
      showFeedback('success', `Event "${newEvent.eventName}" created successfully.`);
      setIsCreateModalOpen(false);
      setNewEvent({
        eventName: '',
        location: '',
        description: '',
        eventType: 'TEAM_PROJECT',
        status: 'ACTIVE',
        startDate: '',
        endDate: '',
        budget: '',
      });
      setFormErrors({});
      await loadData();
    } catch (err) {
      showFeedback('danger', err.message || 'Failed to create event.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleRespondInvite = async (token, action) => {
    try {
      if (action === 'accept') {
        await eventService.acceptInvitation(token);
        showFeedback('success', 'Invitation accepted! You have been added to the event.');
      } else {
        await eventService.declineInvitation(token);
        showFeedback('success', 'Invitation declined.');
      }
      await loadData();
    } catch (err) {
      showFeedback('danger', err.message || `Failed to ${action} invitation.`);
    }
  };

  const filteredEvents = useMemo(() => {
    return events.filter((ev) => {
      const evStatus = ev.status || 'ACTIVE';
      const evType = ev.eventType || 'TEAM_PROJECT';
      if (statusFilter !== 'ALL' && evStatus !== statusFilter) return false;
      if (typeFilter !== 'ALL' && evType !== typeFilter) return false;
      if (searchTerm.trim()) {
        const term = searchTerm.toLowerCase();
        const match =
          ev.eventName?.toLowerCase().includes(term) ||
          ev.location?.toLowerCase().includes(term) ||
          ev.description?.toLowerCase().includes(term) ||
          String(ev.id).includes(term);
        if (!match) return false;
      }
      return true;
    });
  }, [events, searchTerm, statusFilter, typeFilter]);

  const getStatusBadgeStyle = (status) => {
    switch (status) {
      case 'DRAFT':
        return { bg: '#F1F5F9', color: '#475569' };
      case 'COMPLETED':
        return { bg: '#DCFCE7', color: '#15803D' };
      case 'ARCHIVED':
        return { bg: '#E2E8F0', color: '#64748B' };
      default:
        return { bg: '#DBEAFE', color: '#1D4ED8' };
    }
  };

  const getTypeLabel = (type) => {
    return EVENT_TYPES.find((t) => t.value === type)?.label || type || 'Team Project';
  };

  return (
    <div>
      {/* Page Header */}
      <div className="page-header">
        <div className="page-header-left">
          <h1>Events & Shared Workspaces</h1>
          <p>Manage informal trips, team projects, lifecycle statuses, and budget limits</p>
        </div>

        <div className="page-actions">
          <button
            className="btn btn-primary"
            onClick={() => {
              setFormErrors({});
              setNewEvent({
                eventName: '',
                location: '',
                description: '',
                eventType: 'TEAM_PROJECT',
                status: 'ACTIVE',
                startDate: '',
                endDate: '',
                budget: '',
              });
              setIsCreateModalOpen(true);
            }}
          >
            <Plus size={18} />
            <span>Create New Event</span>
          </button>
        </div>
      </div>

      {/* Pending Invitations Inbox */}
      {myInvitations.length > 0 && (
        <div className="card" style={{ marginBottom: '20px', borderColor: '#C7D2FE', backgroundColor: '#EEF2FF' }}>
          <div className="card-body" style={{ padding: '16px 20px' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '10px', fontWeight: 700, color: 'var(--primary)' }}>
              <Mail size={18} />
              <span>You have {myInvitations.length} pending event invitation(s)</span>
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {myInvitations.map((inv) => (
                <div
                  key={inv.id}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    padding: '10px 14px',
                    backgroundColor: '#FFFFFF',
                    borderRadius: '8px',
                    border: '1px solid #E0E7FF',
                    flexWrap: 'wrap',
                    gap: '10px',
                  }}
                >
                  <div>
                    <div style={{ fontSize: '14px', fontWeight: 700 }}>
                      {inv.event?.eventName} <span style={{ fontWeight: 500, color: 'var(--text-secondary)' }}>({inv.event?.location})</span>
                    </div>
                    <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                      Invited by {inv.invitedBy?.name || 'Team Member'}
                      {inv.message ? ` — "${inv.message}"` : ''}
                    </div>
                  </div>
                  <div style={{ display: 'flex', gap: '8px' }}>
                    <button
                      className="btn btn-primary btn-sm"
                      onClick={() => handleRespondInvite(inv.token, 'accept')}
                      style={{ gap: '4px' }}
                    >
                      <Check size={14} /> Accept
                    </button>
                    <button
                      className="btn btn-secondary btn-sm"
                      onClick={() => handleRespondInvite(inv.token, 'decline')}
                    >
                      Decline
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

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

      {/* Filter & View Switcher */}
      <div className="filter-bar" style={{ flexWrap: 'wrap', gap: '12px' }}>
        <div className="search-input-wrapper">
          <Search size={16} className="search-icon" />
          <input
            type="text"
            className="search-input"
            placeholder="Search events by title, location, or description..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
          />
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <select
            className="form-control"
            style={{ width: 'auto', minWidth: '140px', padding: '7px 12px', fontSize: '13px' }}
            value={typeFilter}
            onChange={(e) => setTypeFilter(e.target.value)}
          >
            <option value="ALL">All Types</option>
            {EVENT_TYPES.map((t) => (
              <option key={t.value} value={t.value}>{t.label}</option>
            ))}
          </select>

          <select
            className="form-control"
            style={{ width: 'auto', minWidth: '130px', padding: '7px 12px', fontSize: '13px' }}
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
          >
            <option value="ALL">All Statuses</option>
            {EVENT_STATUSES.map((s) => (
              <option key={s} value={s}>{s}</option>
            ))}
          </select>

          <div style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
            <strong>{filteredEvents.length}</strong> events
          </div>

          <div style={{ display: 'flex', border: '1px solid var(--border-color)', borderRadius: 'var(--radius-md)', overflow: 'hidden' }}>
            <button
              onClick={() => setViewMode('grid')}
              style={{
                padding: '7px 12px',
                backgroundColor: viewMode === 'grid' ? 'var(--primary-light)' : '#FFFFFF',
                color: viewMode === 'grid' ? 'var(--primary)' : 'var(--text-secondary)',
                display: 'flex',
                alignItems: 'center',
              }}
              title="Grid View"
            >
              <LayoutGrid size={16} />
            </button>
            <button
              onClick={() => setViewMode('table')}
              style={{
                padding: '7px 12px',
                backgroundColor: viewMode === 'table' ? 'var(--primary-light)' : '#FFFFFF',
                color: viewMode === 'table' ? 'var(--primary)' : 'var(--text-secondary)',
                display: 'flex',
                alignItems: 'center',
              }}
              title="Table View"
            >
              <List size={16} />
            </button>
          </div>
        </div>
      </div>

      {/* Content Rendering */}
      {loading ? (
        <Loading message="Loading events..." />
      ) : filteredEvents.length === 0 ? (
        <div className="card">
          <div className="empty-state">
            <div className="empty-icon">
              <Calendar size={30} />
            </div>
            <h3 className="empty-title">
              {searchTerm || statusFilter !== 'ALL' || typeFilter !== 'ALL' ? 'No matching events found' : 'No events created yet'}
            </h3>
            <p className="empty-desc">
              {searchTerm ? 'Try adjusting your search or filter selections.' : 'Create your first team event or trip to track expenses and budgets.'}
            </p>
            {!searchTerm && statusFilter === 'ALL' && typeFilter === 'ALL' && (
              <button className="btn btn-primary" onClick={() => setIsCreateModalOpen(true)}>
                <Plus size={16} />
                <span>Create Event</span>
              </button>
            )}
          </div>
        </div>
      ) : viewMode === 'grid' ? (
        <div style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fill, minmax(330px, 1fr))',
          gap: '24px',
        }}>
          {filteredEvents.map((ev) => {
            const memberCount = ev.members?.length || 0;
            const totalSpent = eventExpenseMap[ev.id] || 0;
            const budget = ev.budget ? Number(ev.budget) : 0;
            const utilization = budget > 0 ? Math.min(100, (totalSpent / budget) * 100) : 0;
            const rawPct = budget > 0 ? (totalSpent / budget) * 100 : 0;
            const statusStyle = getStatusBadgeStyle(ev.status || 'ACTIVE');

            return (
              <div
                key={ev.id}
                className="card"
                style={{
                  display: 'flex',
                  flexDirection: 'column',
                  justifyContent: 'space-between',
                }}
              >
                <div style={{ padding: '22px' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px', gap: '8px', flexWrap: 'wrap' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                      <span
                        style={{
                          fontSize: '11px',
                          fontWeight: 700,
                          padding: '2px 8px',
                          borderRadius: '12px',
                          backgroundColor: statusStyle.bg,
                          color: statusStyle.color,
                        }}
                      >
                        {ev.status || 'ACTIVE'}
                      </span>
                      <span
                        style={{
                          fontSize: '11px',
                          fontWeight: 600,
                          padding: '2px 8px',
                          borderRadius: '12px',
                          backgroundColor: '#F3F4F6',
                          color: '#374151',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: '4px',
                        }}
                      >
                        <Tag size={10} />
                        {getTypeLabel(ev.eventType)}
                      </span>
                    </div>

                    <div style={{ display: 'flex', alignItems: 'center', gap: '4px', fontSize: '12px', color: 'var(--text-secondary)' }}>
                      <MapPin size={13} color="var(--primary)" />
                      <span>{ev.location}</span>
                    </div>
                  </div>

                  <h3 style={{ fontSize: '18px', fontWeight: 700, color: 'var(--text-primary)', marginBottom: '4px' }}>
                    {ev.eventName}
                  </h3>
                  {ev.description && (
                    <p style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '8px', lineHeight: 1.4 }}>
                      {ev.description}
                    </p>
                  )}

                  {(ev.startDate || ev.endDate) && (
                    <div style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '12px', color: 'var(--text-secondary)', marginTop: '6px' }}>
                      <Calendar size={13} />
                      <span>{ev.startDate || 'TBD'} &rarr; {ev.endDate || 'TBD'}</span>
                    </div>
                  )}

                  <div style={{
                    marginTop: '16px',
                    padding: '12px',
                    borderRadius: 'var(--radius-md)',
                    backgroundColor: '#F8FAFC',
                    display: 'grid',
                    gridTemplateColumns: '1fr 1fr',
                    gap: '12px',
                  }}>
                    <div>
                      <div style={{ fontSize: '11px', color: 'var(--text-secondary)', textTransform: 'uppercase', fontWeight: 600 }}>
                        Members
                      </div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '6px', marginTop: '4px' }}>
                        <UsersIcon size={15} color="var(--primary)" />
                        <span style={{ fontSize: '15px', fontWeight: 700 }}>{memberCount}</span>
                      </div>
                    </div>

                    <div>
                      <div style={{ fontSize: '11px', color: 'var(--text-secondary)', textTransform: 'uppercase', fontWeight: 600 }}>
                        Total Spent
                      </div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '4px', marginTop: '4px' }}>
                        <span style={{ fontSize: '15px', fontWeight: 700, color: rawPct >= 100 ? '#DC2626' : 'var(--success)' }}>
                          {formatCurrency(totalSpent)}
                        </span>
                      </div>
                    </div>
                  </div>

                  {/* Budget Progress Bar */}
                  {budget > 0 && (
                    <div style={{ marginTop: '14px' }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: '12px', marginBottom: '5px' }}>
                        <span style={{ fontWeight: 600, color: 'var(--text-secondary)' }}>
                          Budget: {formatCurrency(budget)}
                        </span>
                        <span style={{
                          fontWeight: 700,
                          color: rawPct >= 100 ? '#DC2626' : rawPct >= 80 ? '#D97706' : '#16A34A',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: '4px'
                        }}>
                          {rawPct >= 80 && <AlertTriangle size={12} />}
                          {rawPct.toFixed(0)}%
                        </span>
                      </div>
                      <div style={{ height: '7px', borderRadius: '999px', backgroundColor: '#E2E8F0', overflow: 'hidden' }}>
                        <div
                          style={{
                            width: `${utilization}%`,
                            height: '100%',
                            backgroundColor: rawPct >= 100 ? '#DC2626' : rawPct >= 80 ? '#F59E0B' : '#16A34A',
                            transition: 'width 0.3s ease',
                          }}
                        />
                      </div>
                    </div>
                  )}
                </div>

                <div style={{
                  padding: '12px 22px',
                  borderTop: '1px solid var(--border-color)',
                  backgroundColor: '#FFFFFF',
                  display: 'flex',
                  justifyContent: 'flex-end',
                }}>
                  <Link
                    to={`/events/${ev.id}`}
                    className="btn btn-secondary btn-sm"
                    style={{ gap: '6px', width: '100%', justifyContent: 'center' }}
                  >
                    <span>Open Workspace</span>
                    <ArrowRight size={14} />
                  </Link>
                </div>
              </div>
            );
          })}
        </div>
      ) : (
        <div className="table-container">
          <table className="custom-table">
            <thead>
              <tr>
                <th style={{ width: '70px' }}>ID</th>
                <th>Event Name</th>
                <th>Type & Status</th>
                <th>Location</th>
                <th>Members</th>
                <th>Spent / Budget</th>
                <th style={{ textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredEvents.map((ev) => {
                const totalSpent = eventExpenseMap[ev.id] || 0;
                const budget = ev.budget ? Number(ev.budget) : 0;
                const rawPct = budget > 0 ? (totalSpent / budget) * 100 : 0;
                const statusStyle = getStatusBadgeStyle(ev.status || 'ACTIVE');

                return (
                  <tr key={ev.id}>
                    <td style={{ fontWeight: 600, color: 'var(--text-secondary)' }}>#{ev.id}</td>
                    <td>
                      <div style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{ev.eventName}</div>
                      {(ev.startDate || ev.endDate) && (
                        <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                          {ev.startDate || 'TBD'} &rarr; {ev.endDate || 'TBD'}
                        </div>
                      )}
                    </td>
                    <td>
                      <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                        <span style={{ fontSize: '11px', fontWeight: 700, padding: '2px 8px', borderRadius: '12px', backgroundColor: statusStyle.bg, color: statusStyle.color }}>
                          {ev.status || 'ACTIVE'}
                        </span>
                        <span style={{ fontSize: '11px', padding: '2px 8px', borderRadius: '12px', backgroundColor: '#F3F4F6', color: '#374151' }}>
                          {getTypeLabel(ev.eventType)}
                        </span>
                      </div>
                    </td>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '6px', color: 'var(--text-secondary)' }}>
                        <MapPin size={14} />
                        <span>{ev.location}</span>
                      </div>
                    </td>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                        <UsersIcon size={14} color="var(--primary)" />
                        <span>{ev.members?.length || 0}</span>
                      </div>
                    </td>
                    <td>
                      <div style={{ fontWeight: 700, color: rawPct >= 100 ? '#DC2626' : 'var(--success)' }}>
                        {formatCurrency(totalSpent)}
                      </div>
                      {budget > 0 && (
                        <div style={{ fontSize: '11px', color: rawPct >= 80 ? '#D97706' : 'var(--text-secondary)' }}>
                          of {formatCurrency(budget)} ({rawPct.toFixed(0)}%)
                        </div>
                      )}
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      <Link to={`/events/${ev.id}`} className="btn btn-secondary btn-sm" style={{ gap: '4px' }}>
                        <span>Details</span>
                        <ArrowRight size={13} />
                      </Link>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {/* Create Event Modal */}
      <Modal
        isOpen={isCreateModalOpen}
        onClose={() => !isSubmitting && setIsCreateModalOpen(false)}
        title="Create Event / Shared Group"
        footer={
          <>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setIsCreateModalOpen(false)}
              disabled={isSubmitting}
            >
              Cancel
            </button>
            <button
              type="button"
              className="btn btn-primary"
              onClick={handleCreateEvent}
              disabled={isSubmitting}
            >
              {isSubmitting ? 'Creating...' : 'Create Event'}
            </button>
          </>
        }
      >
        <form onSubmit={handleCreateEvent}>
          <div className="form-group">
            <label className="form-label">
              Event Name <span className="req">*</span>
            </label>
            <input
              type="text"
              className={`form-control ${formErrors.eventName ? 'error' : ''}`}
              placeholder="e.g. Goa Trip / Q4 Sprint Offsite"
              value={newEvent.eventName}
              onChange={(e) => {
                setNewEvent({ ...newEvent, eventName: e.target.value });
                if (formErrors.eventName) setFormErrors({ ...formErrors, eventName: null });
              }}
              autoFocus
            />
            {formErrors.eventName && <div className="form-error">{formErrors.eventName}</div>}
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">
                Location / Venue <span className="req">*</span>
              </label>
              <input
                type="text"
                className={`form-control ${formErrors.location ? 'error' : ''}`}
                placeholder="e.g. Hyderabad / Goa"
                value={newEvent.location}
                onChange={(e) => {
                  setNewEvent({ ...newEvent, location: e.target.value });
                  if (formErrors.location) setFormErrors({ ...formErrors, location: null });
                }}
              />
              {formErrors.location && <div className="form-error">{formErrors.location}</div>}
            </div>

            <div className="form-group">
              <label className="form-label">Budget Cap (₹, Optional)</label>
              <input
                type="number"
                step="0.01"
                min="0"
                className={`form-control ${formErrors.budget ? 'error' : ''}`}
                placeholder="e.g. 50000"
                value={newEvent.budget}
                onChange={(e) => setNewEvent({ ...newEvent, budget: e.target.value })}
              />
              {formErrors.budget && <div className="form-error">{formErrors.budget}</div>}
            </div>
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Event Type</label>
              <select
                className="form-control"
                value={newEvent.eventType}
                onChange={(e) => setNewEvent({ ...newEvent, eventType: e.target.value })}
              >
                {EVENT_TYPES.map((t) => (
                  <option key={t.value} value={t.value}>{t.label}</option>
                ))}
              </select>
            </div>

            <div className="form-group">
              <label className="form-label">Initial Status</label>
              <select
                className="form-control"
                value={newEvent.status}
                onChange={(e) => setNewEvent({ ...newEvent, status: e.target.value })}
              >
                {EVENT_STATUSES.map((s) => (
                  <option key={s} value={s}>{s}</option>
                ))}
              </select>
            </div>
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Start Date</label>
              <input
                type="date"
                className="form-control"
                value={newEvent.startDate}
                onChange={(e) => setNewEvent({ ...newEvent, startDate: e.target.value })}
              />
            </div>

            <div className="form-group">
              <label className="form-label">End Date</label>
              <input
                type="date"
                className={`form-control ${formErrors.endDate ? 'error' : ''}`}
                value={newEvent.endDate}
                onChange={(e) => setNewEvent({ ...newEvent, endDate: e.target.value })}
              />
              {formErrors.endDate && <div className="form-error">{formErrors.endDate}</div>}
            </div>
          </div>

          <div className="form-group">
            <label className="form-label">Description / Purpose (Optional)</label>
            <textarea
              rows={2}
              className="form-control"
              placeholder="Brief notes about participants, reimbursement rules, or trip schedule..."
              value={newEvent.description}
              onChange={(e) => setNewEvent({ ...newEvent, description: e.target.value })}
            />
          </div>
        </form>
      </Modal>
    </div>
  );
}
