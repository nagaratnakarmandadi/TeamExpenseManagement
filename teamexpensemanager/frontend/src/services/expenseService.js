import api from './api';

export const expenseService = {
  // GET /api/expenses
  getAllExpenses: async () => {
    const response = await api.get('/api/expenses');
    return response.data;
  },

  // GET /api/expenses/{id}
  getExpenseById: async (id) => {
    const response = await api.get(`/api/expenses/${id}`);
    return response.data;
  },

  // GET /api/expenses/event/{eventId}
  getExpensesByEvent: async (eventId) => {
    const response = await api.get(`/api/expenses/event/${eventId}`);
    return response.data;
  },

  // POST /api/expenses
  createExpense: async (expenseData) => {
    const response = await api.post('/api/expenses', expenseData);
    return response.data;
  },

  // PUT /api/expenses/{id}
  updateExpense: async (id, expenseData) => {
    const response = await api.put(`/api/expenses/${id}`, expenseData);
    return response.data;
  },

  // PATCH /api/expenses/{id}/approval
  updateApprovalStatus: async (id, approvalData) => {
    const response = await api.patch(`/api/expenses/${id}/approval`, approvalData);
    return response.data;
  },

  // DELETE /api/expenses/{id}
  deleteExpense: async (id) => {
    const response = await api.delete(`/api/expenses/${id}`);
    return response.data;
  },

  // POST /api/expenses/{id}/attachments
  uploadAttachment: async (expenseId, file) => {
    const formData = new FormData();
    formData.append('file', file);
    const response = await api.post(`/api/expenses/${expenseId}/attachments`, formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return response.data;
  },

  // GET /api/expenses/{id}/attachments
  getAttachments: async (expenseId) => {
    const response = await api.get(`/api/expenses/${expenseId}/attachments`);
    return response.data;
  },

  // GET /api/expenses/attachments/{attachmentId}/download (authenticated blob)
  downloadAttachmentBlob: async (attachmentId) => {
    const response = await api.get(`/api/expenses/attachments/${attachmentId}/download`, {
      responseType: 'blob',
    });
    return response.data;
  },

  // DELETE /api/expenses/attachments/{attachmentId}
  deleteAttachment: async (attachmentId) => {
    const response = await api.delete(`/api/expenses/attachments/${attachmentId}`);
    return response.data;
  },

  // POST /api/expenses/ocr-parse
  parseReceiptOcr: async (file) => {
    const formData = new FormData();
    formData.append('file', file);
    const response = await api.post('/api/expenses/ocr-parse', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return response.data;
  },
};
