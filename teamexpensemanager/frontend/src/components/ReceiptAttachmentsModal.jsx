import React, { useState, useEffect, useCallback } from 'react';
import { Upload, Trash2, ExternalLink, FileText, Image as ImageIcon, AlertCircle } from 'lucide-react';
import Modal from './Modal';
import { expenseService } from '../services/expenseService';

export default function ReceiptAttachmentsModal({ isOpen, onClose, expense, onUpdated }) {
  const [attachments, setAttachments] = useState([]);
  const [loading, setLoading] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState(null);

  const expenseId = expense?.id;

  const fetchAttachments = useCallback(async () => {
    if (!expenseId) return;
    try {
      setLoading(true);
      setError(null);
      const data = await expenseService.getAttachments(expenseId);
      setAttachments(data || []);
    } catch (err) {
      setError(err.message || 'Failed to load attachments');
    } finally {
      setLoading(false);
    }
  }, [expenseId]);

  useEffect(() => {
    if (!isOpen || !expenseId) return undefined;
    const timer = setTimeout(() => {
      fetchAttachments();
    }, 0);
    return () => clearTimeout(timer);
  }, [isOpen, expenseId, fetchAttachments]);

  const handleFileChange = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;

    try {
      setUploading(true);
      setError(null);
      await expenseService.uploadAttachment(expense.id, file);
      await fetchAttachments();
      if (onUpdated) onUpdated();
    } catch (err) {
      setError(err.message || 'Failed to upload receipt file');
    } finally {
      setUploading(false);
      e.target.value = '';
    }
  };

  const handleViewOrDownload = async (attachment) => {
    try {
      const blob = await expenseService.downloadAttachmentBlob(attachment.id);
      const url = window.URL.createObjectURL(blob);
      window.open(url, '_blank', 'noopener,noreferrer');
      setTimeout(() => window.URL.revokeObjectURL(url), 60000);
    } catch (err) {
      setError(err.message || 'Could not open attachment');
    }
  };

  const handleDelete = async (attachmentId) => {
    try {
      setError(null);
      await expenseService.deleteAttachment(attachmentId);
      await fetchAttachments();
      if (onUpdated) onUpdated();
    } catch (err) {
      setError(err.message || 'Failed to delete attachment');
    }
  };

  const formatSize = (bytes) => {
    if (!bytes) return '0 B';
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={`Receipts for "${expense?.description || 'Expense'}"`}
      footer={
        <button type="button" className="btn btn-secondary" onClick={onClose}>
          Close
        </button>
      }
    >
      {error && (
        <div className="alert alert-danger" style={{ fontSize: '13px', marginBottom: '14px' }}>
          <AlertCircle size={16} />
          <div>{error}</div>
        </div>
      )}

      {/* Upload Dropzone */}
      <label
        style={{
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
          gap: '8px',
          padding: '20px',
          border: '2px dashed #CBD5E1',
          borderRadius: 'var(--radius-md)',
          backgroundColor: '#F8FAFC',
          cursor: uploading ? 'not-allowed' : 'pointer',
          marginBottom: '18px',
          textAlign: 'center',
        }}
      >
        <Upload size={22} color="var(--primary)" />
        <div style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-primary)' }}>
          {uploading ? 'Uploading receipt...' : 'Click to upload receipt (PNG, JPG, WEBP, PDF up to 10MB)'}
        </div>
        <input
          type="file"
          accept="image/png,image/jpeg,image/webp,image/gif,application/pdf"
          onChange={handleFileChange}
          disabled={uploading}
          style={{ display: 'none' }}
        />
      </label>

      {/* Existing Attachments */}
      <div style={{ fontSize: '12px', fontWeight: 700, textTransform: 'uppercase', color: 'var(--text-secondary)', marginBottom: '10px' }}>
        Uploaded Receipts ({attachments.length})
      </div>

      {loading ? (
        <div style={{ fontSize: '13px', color: 'var(--text-secondary)', padding: '16px 0' }}>Loading attachments...</div>
      ) : attachments.length === 0 ? (
        <div style={{ fontSize: '13px', color: 'var(--text-muted)', padding: '16px', textAlign: 'center', backgroundColor: '#F8FAFC', borderRadius: '8px' }}>
          No receipts uploaded for this expense yet.
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', maxHeight: '240px', overflowY: 'auto' }}>
          {attachments.map((att) => (
            <div
              key={att.id}
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                padding: '10px 12px',
                border: '1px solid var(--border-color)',
                borderRadius: '8px',
                backgroundColor: '#FFFFFF',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0 }}>
                {att.contentType === 'application/pdf' ? (
                  <FileText size={18} color="#DC2626" />
                ) : (
                  <ImageIcon size={18} color="var(--primary)" />
                )}
                <div style={{ minWidth: 0 }}>
                  <div style={{ fontSize: '13px', fontWeight: 600, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {att.fileName}
                  </div>
                  <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                    {formatSize(att.fileSize)} &bull; {att.uploadedAt ? new Date(att.uploadedAt).toLocaleString() : ''}
                  </div>
                </div>
              </div>

              <div style={{ display: 'flex', alignItems: 'center', gap: '6px', flexShrink: 0 }}>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => handleViewOrDownload(att)}
                  title="Preview / Download Receipt"
                  style={{ gap: '4px', padding: '5px 10px' }}
                >
                  <ExternalLink size={13} />
                  <span>View</span>
                </button>
                <button
                  type="button"
                  className="btn-icon danger"
                  onClick={() => handleDelete(att.id)}
                  title="Delete Receipt"
                  style={{ width: '30px', height: '30px' }}
                >
                  <Trash2 size={14} />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </Modal>
  );
}
