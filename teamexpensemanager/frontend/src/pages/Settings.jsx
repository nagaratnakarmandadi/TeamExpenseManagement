import React, { useState, useEffect } from 'react';
import {
  CheckCircle2,
  AlertCircle,
  RefreshCw,
  ExternalLink,
  QrCode,
  Save,
  User,
  Key,
  Building2,
  Copy,
  LogOut
} from 'lucide-react';
import api from '../services/api';
import { userService } from '../services/userService';
import { authService } from '../services/authService';
import { organizationService } from '../services/organizationService';

export default function Settings() {
  const [backendStatus, setBackendStatus] = useState('checking');
  const [latency, setLatency] = useState(null);
  const [errorMessage, setErrorMessage] = useState(null);

  // User Profile & UPI Form (Phase 10)
  const [profile, setProfile] = useState({
    name: '',
    email: '',
    upiId: '',
    department: '',
    phone: '',
  });
  const [savingProfile, setSavingProfile] = useState(false);
  const [profileFeedback, setProfileFeedback] = useState(null);

  // Change Password & Session Security
  const [pwdForm, setPwdForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' });
  const [savingPwd, setSavingPwd] = useState(false);
  const [revokingSessions, setRevokingSessions] = useState(false);
  const [pwdFeedback, setPwdFeedback] = useState(null);

  // Organization / Workspace Card
  const currentUser = authService.getUser();
  const isAdmin = currentUser?.role === 'ADMIN';
  const [orgForm, setOrgForm] = useState({ name: '', slug: '', inviteCode: '', gstin: '', baseCurrency: 'INR' });
  const [savingOrg, setSavingOrg] = useState(false);
  const [orgFeedback, setOrgFeedback] = useState(null);

  const checkConnection = async () => {
    setBackendStatus('checking');
    const start = performance.now();
    try {
      await api.get('/api/users/getUsersList');
      const diff = Math.round(performance.now() - start);
      setLatency(diff);
      setBackendStatus('connected');
      setErrorMessage(null);
    } catch (err) {
      setBackendStatus('error');
      setErrorMessage(err.message || 'Cannot reach Spring Boot server at port 9191');
    }
  };

  const loadMyProfile = async () => {
    try {
      const me = await userService.getMyProfile();
      setProfile({
        name: me.name || '',
        email: me.email || '',
        upiId: me.upiId || '',
        department: me.department || '',
        phone: me.phone || '',
      });
    } catch {
      // Ignore if unauthenticated or unavailable
    }
  };

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    if (!profile.name.trim()) {
      setProfileFeedback({ type: 'danger', message: 'Full name is required.' });
      return;
    }

    try {
      setSavingProfile(true);
      setProfileFeedback(null);
      const updated = await userService.updateMyProfile({
        name: profile.name.trim(),
        upiId: profile.upiId.trim() || null,
        department: profile.department.trim() || null,
        phone: profile.phone.trim() || null,
      });

      const stored = localStorage.getItem('auth_user');
      if (stored) {
        try {
          const parsed = JSON.parse(stored);
          parsed.name = updated.name;
          localStorage.setItem('auth_user', JSON.stringify(parsed));
        } catch {
          // ignore
        }
      }

      setProfileFeedback({
        type: 'success',
        message: 'Profile & UPI payment handle saved! Others can now scan your UPI QR code when settling debts.',
      });
    } catch (err) {
      setProfileFeedback({ type: 'danger', message: err.message || 'Failed to update profile.' });
    } finally {
      setSavingProfile(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    if (!pwdForm.currentPassword || pwdForm.newPassword.length < 6) {
      setPwdFeedback({ type: 'danger', message: 'Current password is required and new password must be at least 6 characters.' });
      return;
    }
    if (pwdForm.newPassword !== pwdForm.confirmPassword) {
      setPwdFeedback({ type: 'danger', message: 'New passwords do not match.' });
      return;
    }

    try {
      setSavingPwd(true);
      setPwdFeedback(null);
      await authService.changePassword(pwdForm.currentPassword, pwdForm.newPassword);
      setPwdFeedback({ type: 'success', message: 'Password updated successfully.' });
      setPwdForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
    } catch (err) {
      setPwdFeedback({ type: 'danger', message: err.message || 'Failed to change password.' });
    } finally {
      setSavingPwd(false);
    }
  };

  const loadOrganization = async () => {
    try {
      const org = await organizationService.getCurrentOrganization();
      setOrgForm({
        name: org.name || '',
        slug: org.slug || '',
        inviteCode: org.inviteCode || '',
        gstin: org.gstin || '',
        baseCurrency: org.baseCurrency || 'INR',
      });
    } catch {
      // ignore
    }
  };

  useEffect(() => {
    const timer = setTimeout(() => {
      checkConnection();
      loadMyProfile();
      loadOrganization();
    }, 0);
    return () => clearTimeout(timer);
  }, []);

  const handleSaveOrg = async (e) => {
    e.preventDefault();
    if (!orgForm.name.trim()) {
      setOrgFeedback({ type: 'danger', message: 'Workspace name is required.' });
      return;
    }
    try {
      setSavingOrg(true);
      setOrgFeedback(null);
      const updated = await organizationService.updateCurrentOrganization({
        name: orgForm.name.trim(),
        gstin: orgForm.gstin.trim() || null,
        baseCurrency: orgForm.baseCurrency || 'INR',
      });
      const stored = localStorage.getItem('auth_user');
      if (stored) {
        try {
          const parsed = JSON.parse(stored);
          parsed.organizationName = updated.name;
          localStorage.setItem('auth_user', JSON.stringify(parsed));
        } catch {
          // ignore
        }
      }
      setOrgFeedback({ type: 'success', message: 'Workspace details updated.' });
    } catch (err) {
      setOrgFeedback({ type: 'danger', message: err.message || 'Failed to update workspace.' });
    } finally {
      setSavingOrg(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div className="page-header-left">
          <h1>Settings, UPI Profile & Diagnostics</h1>
          <p>Configure your UPI settlement handle, department metadata, and inspect system health</p>
        </div>

        <div className="page-actions">
          <button className="btn btn-secondary btn-sm" onClick={checkConnection} style={{ gap: '6px' }}>
            <RefreshCw size={14} />
            <span>Retest Connection</span>
          </button>
        </div>
      </div>

      {/* Workspace / Organization Multi-Tenant Card */}
      <div className="card" style={{ marginBottom: '24px' }}>
        <div className="card-header">
          <div>
            <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Building2 size={18} color="var(--primary)" />
              <span>Workspace & Organization Isolation</span>
            </h3>
            <p className="card-subtitle">Share your workspace invite code with teammates to onboard them directly into your isolated tenant</p>
          </div>
          {orgForm.inviteCode && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => {
                navigator.clipboard?.writeText(orgForm.inviteCode);
                setOrgFeedback({ type: 'success', message: `Copied invite code: ${orgForm.inviteCode}` });
              }}
              style={{ gap: '6px' }}
            >
              <Copy size={13} />
              <span>Invite Code: {orgForm.inviteCode}</span>
            </button>
          )}
        </div>
        <div className="card-body">
          {orgFeedback && (
            <div className={`alert alert-${orgFeedback.type}`} style={{ marginBottom: '16px' }}>
              {orgFeedback.type === 'danger' ? <AlertCircle size={18} /> : <CheckCircle2 size={18} />}
              <div>{orgFeedback.message}</div>
            </div>
          )}

          <form onSubmit={handleSaveOrg}>
            <div className="form-row">
              <div className="form-group">
                <label className="form-label">Workspace Name <span className="req">*</span></label>
                <input
                  type="text"
                  className="form-control"
                  value={orgForm.name}
                  disabled={!isAdmin}
                  onChange={(e) => setOrgForm({ ...orgForm, name: e.target.value })}
                />
              </div>

              <div className="form-group">
                <label className="form-label">Organization GSTIN (Optional)</label>
                <input
                  type="text"
                  className="form-control"
                  placeholder="15-char corporate GSTIN"
                  value={orgForm.gstin}
                  disabled={!isAdmin}
                  onChange={(e) => setOrgForm({ ...orgForm, gstin: e.target.value.toUpperCase() })}
                />
              </div>

              <div className="form-group">
                <label className="form-label">Base Workspace Currency</label>
                <select
                  className="form-control"
                  value={orgForm.baseCurrency}
                  disabled={!isAdmin}
                  onChange={(e) => setOrgForm({ ...orgForm, baseCurrency: e.target.value })}
                >
                  {['INR', 'USD', 'EUR', 'GBP', 'AED', 'SGD', 'AUD', 'CAD', 'JPY'].map((c) => (
                    <option key={c} value={c}>{c}</option>
                  ))}
                </select>
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: '8px' }}>
              <span style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                Workspace Slug: <code>{orgForm.slug || 'default-team'}</code>
              </span>
              {isAdmin && (
                <button type="submit" className="btn btn-primary btn-sm" disabled={savingOrg} style={{ gap: '6px' }}>
                  <Save size={14} />
                  <span>{savingOrg ? 'Saving...' : 'Save Workspace'}</span>
                </button>
              )}
            </div>
          </form>
        </div>
      </div>

      {/* My Payment & UPI Profile Card */}
      <div className="card" style={{ marginBottom: '24px' }}>
        <div className="card-header">
          <div>
            <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <QrCode size={18} color="var(--primary)" />
              <span>My Profile & UPI Receive Handle</span>
            </h3>
            <p className="card-subtitle">
              Add your UPI ID so teammates get an instant scannable UPI QR code to settle debts with you
            </p>
          </div>
          {profile.upiId && (
            <span className="badge badge-success">
              <CheckCircle2 size={12} /> UPI Ready
            </span>
          )}
        </div>
        <div className="card-body">
          {profileFeedback && (
            <div className={`alert alert-${profileFeedback.type}`} style={{ marginBottom: '16px' }}>
              {profileFeedback.type === 'danger' ? <AlertCircle size={18} /> : <CheckCircle2 size={18} />}
              <div>{profileFeedback.message}</div>
            </div>
          )}

          <form onSubmit={handleSaveProfile}>
            <div className="form-row">
              <div className="form-group">
                <label className="form-label">Full Name <span className="req">*</span></label>
                <input
                  type="text"
                  className="form-control"
                  value={profile.name}
                  onChange={(e) => setProfile({ ...profile, name: e.target.value })}
                />
              </div>

              <div className="form-group">
                <label className="form-label">UPI ID (VPA)</label>
                <input
                  type="text"
                  className="form-control"
                  placeholder="e.g. yourname@okicici or 9876543210@ybl"
                  value={profile.upiId}
                  onChange={(e) => setProfile({ ...profile, upiId: e.target.value })}
                />
              </div>
            </div>

            <div className="form-row">
              <div className="form-group">
                <label className="form-label">Department / Group</label>
                <input
                  type="text"
                  className="form-control"
                  placeholder="e.g. Engineering / Product / Friends"
                  value={profile.department}
                  onChange={(e) => setProfile({ ...profile, department: e.target.value })}
                />
              </div>

              <div className="form-group">
                <label className="form-label">Phone Number</label>
                <input
                  type="text"
                  className="form-control"
                  placeholder="e.g. +91 98765 43210"
                  value={profile.phone}
                  onChange={(e) => setProfile({ ...profile, phone: e.target.value })}
                />
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: '8px' }}>
              <span style={{ fontSize: '12px', color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: '6px' }}>
                <User size={13} /> Account Email: <strong>{profile.email || '—'}</strong>
              </span>
              <button type="submit" className="btn btn-primary btn-sm" disabled={savingProfile} style={{ gap: '6px' }}>
                <Save size={14} />
                <span>{savingProfile ? 'Saving...' : 'Save UPI & Profile'}</span>
              </button>
            </div>
          </form>
        </div>
      </div>

      {/* Change Password Card */}
      <div className="card" style={{ marginBottom: '24px' }}>
        <div className="card-header">
          <div>
            <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Key size={18} color="var(--primary)" />
              <span>Account Security & Password</span>
            </h3>
            <p className="card-subtitle">Update your sign-in password securely using BCrypt verification</p>
          </div>
        </div>
        <div className="card-body">
          {pwdFeedback && (
            <div className={`alert alert-${pwdFeedback.type}`} style={{ marginBottom: '16px' }}>
              {pwdFeedback.type === 'danger' ? <AlertCircle size={18} /> : <CheckCircle2 size={18} />}
              <div>{pwdFeedback.message}</div>
            </div>
          )}

          <form onSubmit={handleChangePassword}>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '16px' }}>
              <div className="form-group">
                <label className="form-label">Current Password <span className="req">*</span></label>
                <input
                  type="password"
                  className="form-control"
                  value={pwdForm.currentPassword}
                  onChange={(e) => setPwdForm({ ...pwdForm, currentPassword: e.target.value })}
                />
              </div>

              <div className="form-group">
                <label className="form-label">New Password (min 6 chars) <span className="req">*</span></label>
                <input
                  type="password"
                  className="form-control"
                  value={pwdForm.newPassword}
                  onChange={(e) => setPwdForm({ ...pwdForm, newPassword: e.target.value })}
                />
              </div>

              <div className="form-group">
                <label className="form-label">Confirm New Password <span className="req">*</span></label>
                <input
                  type="password"
                  className="form-control"
                  value={pwdForm.confirmPassword}
                  onChange={(e) => setPwdForm({ ...pwdForm, confirmPassword: e.target.value })}
                />
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap', marginTop: '8px' }}>
              <button
                type="button"
                className="btn btn-danger btn-sm"
                disabled={revokingSessions}
                style={{ gap: '6px' }}
                onClick={async () => {
                  try {
                    setRevokingSessions(true);
                    await authService.logoutAll();
                  } catch (err) {
                    setPwdFeedback({ type: 'danger', message: err.message || 'Failed to revoke sessions.' });
                    setRevokingSessions(false);
                  }
                }}
              >
                <LogOut size={14} />
                <span>{revokingSessions ? 'Revoking...' : 'Sign Out All Devices'}</span>
              </button>
              <button type="submit" className="btn btn-secondary btn-sm" disabled={savingPwd} style={{ gap: '6px' }}>
                <Key size={14} />
                <span>{savingPwd ? 'Updating...' : 'Update Password'}</span>
              </button>
            </div>
          </form>
        </div>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '24px' }}>
        {/* Backend Connectivity Card */}
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Spring Boot Backend Health</h3>
              <p className="card-subtitle">Active REST API endpoint check</p>
            </div>
            {backendStatus === 'connected' ? (
              <span className="badge badge-success"><CheckCircle2 size={12} /> Connected</span>
            ) : backendStatus === 'checking' ? (
              <span className="badge badge-warning"><RefreshCw size={12} /> Probing</span>
            ) : (
              <span className="badge badge-danger"><AlertCircle size={12} /> Offline</span>
            )}
          </div>
          <div className="card-body">
            <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid var(--border-light)', paddingBottom: '12px' }}>
                <span style={{ fontSize: '14px', color: 'var(--text-secondary)' }}>Server Target:</span>
                <strong style={{ fontSize: '14px' }}>http://localhost:9191</strong>
              </div>

              <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid var(--border-light)', paddingBottom: '12px' }}>
                <span style={{ fontSize: '14px', color: 'var(--text-secondary)' }}>Vite Dev Proxy:</span>
                <strong style={{ fontSize: '14px' }}>/api &rarr; :9191</strong>
              </div>

              <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid var(--border-light)', paddingBottom: '12px' }}>
                <span style={{ fontSize: '14px', color: 'var(--text-secondary)' }}>Response Time:</span>
                <strong style={{ fontSize: '14px', color: latency < 100 ? 'var(--success)' : 'inherit' }}>
                  {latency !== null ? `${latency} ms` : '—'}
                </strong>
              </div>

              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span style={{ fontSize: '14px', color: 'var(--text-secondary)' }}>Thymeleaf Login Shell:</span>
                <a
                  href="http://localhost:9191/login"
                  target="_blank"
                  rel="noreferrer"
                  style={{ fontSize: '14px', color: 'var(--primary)', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '4px' }}
                >
                  <span>Open :9191/login</span>
                  <ExternalLink size={13} />
                </a>
              </div>

              {errorMessage && (
                <div className="alert alert-danger" style={{ marginTop: '10px', fontSize: '13px' }}>
                  {errorMessage}
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Database & Architecture Card */}
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Database & Schema</h3>
              <p className="card-subtitle">MySQL schema tables in database "expenses"</p>
            </div>
            <span className="badge badge-primary">MySQL 8.0</span>
          </div>
          <div className="card-body">
            <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
              {[
                ['Core Entities', 'user71, event71, expenses71, event_members'],
                ['Multi-Tenant Workspaces', 'organizations71'],
                ['Expense Splits', 'expense_splits71'],
                ['Settlements Ledger', 'settlements71'],
                ['Receipts Storage', 'expense_attachments71'],
                ['Event Invitations', 'event_invitations71'],
                ['Audit Trail', 'audit_logs71'],
              ].map(([label, table]) => (
                <div key={label} style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid var(--border-light)', paddingBottom: '10px', gap: '8px' }}>
                  <span style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>{label}:</span>
                  <code style={{ fontSize: '12px', backgroundColor: '#F1F5F9', padding: '2px 6px', borderRadius: '4px' }}>{table}</code>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
