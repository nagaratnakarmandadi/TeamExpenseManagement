import React, { useState, useEffect, useRef } from 'react';
import { Menu, Bell, Plus, ShieldCheck, AlertTriangle, Mail, Clock, CheckCircle2 } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { authService } from '../services/authService';
import { eventService } from '../services/eventService';
import { expenseService } from '../services/expenseService';
import { reportService } from '../services/reportService';

export default function Navbar({ onMenuToggle, onOpenNewExpense }) {
  const navigate = useNavigate();
  const [currentUser] = useState(() => authService.getUser());
  const [notificationsOpen, setNotificationsOpen] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [todayFormatted] = useState(() =>
    new Intl.DateTimeFormat('en-US', {
      weekday: 'short',
      month: 'short',
      day: 'numeric',
      year: 'numeric',
    }).format(new Date())
  );
  const dropdownRef = useRef(null);

  const loadNotifications = async (user) => {
    try {
      const [invites, summary, allExpenses] = await Promise.all([
        eventService.getMyInvitations().catch(() => []),
        reportService.getOrganizationSummary().catch(() => null),
        user?.role === 'ADMIN' || user?.role === 'MANAGER'
          ? expenseService.getAllExpenses().catch(() => [])
          : Promise.resolve([]),
      ]);

      const items = [];

      (invites || [])
        .filter((inv) => inv.status === 'PENDING')
        .forEach((inv) => {
          items.push({
            id: `inv-${inv.id}`,
            type: 'invite',
            title: `Invitation: ${inv.event?.eventName}`,
            subtitle: `From ${inv.invitedBy?.name || 'team member'}`,
            path: '/events',
          });
        });

      (allExpenses || [])
        .filter((exp) => exp.approvalStatus === 'PENDING')
        .forEach((exp) => {
          items.push({
            id: `app-${exp.id}`,
            type: 'approval',
            title: `Approval Needed: ${exp.description}`,
            subtitle: `₹${exp.amount} • ${exp.event?.eventName || 'Event'}`,
            path: `/events/${exp.event?.id || ''}`,
          });
        });

      (summary?.budgetSummaries || [])
        .filter((b) => b.alertLevel === 'WARNING' || b.alertLevel === 'EXCEEDED')
        .forEach((b) => {
          items.push({
            id: `bud-${b.eventId}`,
            type: 'budget',
            title: `${b.alertLevel === 'EXCEEDED' ? 'Budget Exceeded' : 'Budget Warning (80%+)'}: ${b.eventName}`,
            subtitle: b.alertMessage,
            path: `/events/${b.eventId}`,
          });
        });

      setNotifications(items);
    } catch {
      // Ignore silent background notification errors
    }
  };

  useEffect(() => {
    if (!currentUser) return undefined;
    const timer = setTimeout(() => {
      loadNotifications(currentUser);
    }, 0);
    return () => clearTimeout(timer);
  }, [currentUser]);

  useEffect(() => {
    const handleOutsideClick = (e) => {
      if (dropdownRef.current && !dropdownRef.current.contains(e.target)) {
        setNotificationsOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, []);

  return (
    <header
      style={{
        height: 'var(--navbar-height)',
        backgroundColor: '#FFFFFF',
        borderBottom: '1px solid var(--border-color)',
        padding: '0 36px',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'space-between',
        position: 'sticky',
        top: 0,
        zIndex: 40,
        boxShadow: 'var(--shadow-sm)',
      }}
      className="top-navbar"
    >
      {/* Left: Mobile Toggle & System Date */}
      <div style={{ display: 'flex', alignItems: 'center', gap: '16px' }}>
        <button
          onClick={onMenuToggle}
          className="mobile-menu-trigger"
          style={{
            display: 'none',
            padding: '8px',
            borderRadius: 'var(--radius-sm)',
            color: 'var(--text-primary)',
          }}
          title="Open Menu"
        >
          <Menu size={22} />
        </button>

        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <span style={{ fontSize: '15px', fontWeight: 700, color: 'var(--text-primary)' }}>
              {currentUser?.organizationName || 'Expense Workspace'}
            </span>
            <span
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '4px',
                fontSize: '11px',
                padding: '2px 8px',
                borderRadius: '12px',
                backgroundColor: '#ECFDF5',
                color: '#059669',
                fontWeight: 600,
              }}
            >
              <ShieldCheck size={12} /> JWT Auth Active
            </span>
          </div>
          <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
            {todayFormatted}
          </div>
        </div>
      </div>

      {/* Right: Actions, Notifications, Profile */}
      <div style={{ display: 'flex', alignItems: 'center', gap: '14px' }}>
        <button
          onClick={() => {
            if (onOpenNewExpense) {
              onOpenNewExpense();
            } else {
              navigate('/expenses');
            }
          }}
          className="btn btn-primary btn-sm"
          style={{ gap: '6px' }}
        >
          <Plus size={16} />
          <span>Record Expense</span>
        </button>

        {/* Live Notification Bell */}
        <div style={{ position: 'relative' }} ref={dropdownRef}>
          <button
            className="btn-icon"
            title="Notifications"
            onClick={() => {
              const next = !notificationsOpen;
              setNotificationsOpen(next);
              if (next && currentUser) loadNotifications(currentUser);
            }}
            style={{ position: 'relative' }}
          >
            <Bell size={18} />
            {notifications.length > 0 && (
              <span
                style={{
                  position: 'absolute',
                  top: '-4px',
                  right: '-4px',
                  minWidth: '17px',
                  height: '17px',
                  padding: '0 4px',
                  borderRadius: '999px',
                  backgroundColor: '#DC2626',
                  color: '#FFFFFF',
                  fontSize: '10px',
                  fontWeight: 700,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  border: '2px solid #FFFFFF',
                }}
              >
                {notifications.length}
              </span>
            )}
          </button>

          {notificationsOpen && (
            <div
              style={{
                position: 'absolute',
                top: '44px',
                right: 0,
                width: '320px',
                backgroundColor: '#FFFFFF',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-md)',
                boxShadow: '0 10px 25px rgba(15, 23, 42, 0.12)',
                zIndex: 100,
                overflow: 'hidden',
              }}
            >
              <div style={{ padding: '12px 16px', borderBottom: '1px solid var(--border-light)', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: '13px', fontWeight: 700 }}>Notifications</span>
                <span style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>{notifications.length} active</span>
              </div>

              <div style={{ maxHeight: '300px', overflowY: 'auto' }}>
                {notifications.length === 0 ? (
                  <div style={{ padding: '24px 16px', textAlign: 'center', color: 'var(--text-secondary)', fontSize: '13px' }}>
                    <CheckCircle2 size={22} color="#16A34A" style={{ marginBottom: '6px' }} />
                    <div>You are all caught up!</div>
                  </div>
                ) : (
                  notifications.map((n) => (
                    <button
                      key={n.id}
                      onClick={() => {
                        setNotificationsOpen(false);
                        navigate(n.path);
                      }}
                      style={{
                        width: '100%',
                        textAlign: 'left',
                        padding: '12px 16px',
                        borderBottom: '1px solid var(--border-light)',
                        display: 'flex',
                        alignItems: 'flex-start',
                        gap: '10px',
                        backgroundColor: '#FFFFFF',
                      }}
                    >
                      <div style={{ marginTop: '2px', flexShrink: 0 }}>
                        {n.type === 'budget' ? (
                          <AlertTriangle size={16} color="#D97706" />
                        ) : n.type === 'invite' ? (
                          <Mail size={16} color="var(--primary)" />
                        ) : (
                          <Clock size={16} color="#0284C7" />
                        )}
                      </div>
                      <div>
                        <div style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-primary)' }}>{n.title}</div>
                        <div style={{ fontSize: '11px', color: 'var(--text-secondary)', marginTop: '2px' }}>{n.subtitle}</div>
                      </div>
                    </button>
                  ))
                )}
              </div>
            </div>
          )}
        </div>

        {/* User Pill with Role Indicator or Sign In */}
        {currentUser ? (
          <div
            onClick={() => navigate('/settings')}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '8px',
              padding: '4px 12px 4px 6px',
              borderRadius: 'var(--radius-full)',
              border: '1px solid var(--border-color)',
              backgroundColor: '#F8FAFC',
              cursor: 'pointer',
            }}
            title="Profile & Settings"
          >
            <div
              style={{
                width: '28px',
                height: '28px',
                borderRadius: '50%',
                backgroundColor: 'var(--primary)',
                color: '#FFFFFF',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                fontSize: '12px',
                fontWeight: 700,
              }}
            >
              {(currentUser.name || currentUser.email || 'U').charAt(0).toUpperCase()}
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', lineHeight: 1.2 }}>
              <span style={{ fontSize: '12px', fontWeight: 700, color: 'var(--text-primary)' }}>
                {currentUser.name || currentUser.email}
              </span>
              <span style={{ fontSize: '10px', fontWeight: 600, color: 'var(--text-secondary)' }}>
                {currentUser.role || 'MEMBER'}
              </span>
            </div>
          </div>
        ) : (
          <button
            onClick={() => navigate('/login')}
            className="btn btn-outline btn-sm"
          >
            Sign In
          </button>
        )}
      </div>

      <style>{`
        @media (max-width: 992px) {
          .top-navbar {
            padding: 0 16px !important;
          }
          .mobile-menu-trigger {
            display: block !important;
          }
        }
      `}</style>
    </header>
  );
}
