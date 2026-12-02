import api from './api';

export const eventService = {
  // GET /api/v1/events
  getAllEvents: async () => {
    const response = await api.get('/api/v1/events');
    return response.data;
  },

  // GET /api/v1/events/{id}
  getEventById: async (id) => {
    const response = await api.get(`/api/v1/events/${id}`);
    return response.data;
  },

  // POST /api/v1/events
  createEvent: async (eventData) => {
    const response = await api.post('/api/v1/events', eventData);
    return response.data;
  },

  // PUT /api/v1/events/{id}
  updateEvent: async (id, eventData) => {
    const response = await api.put(`/api/v1/events/${id}`, eventData);
    return response.data;
  },

  // PATCH /api/v1/events/{id}/status?status=...
  updateEventStatus: async (id, status) => {
    const response = await api.patch(`/api/v1/events/${id}/status`, null, {
      params: { status },
    });
    return response.data;
  },

  // GET /api/v1/events/{id}/budget-summary
  getBudgetSummary: async (id) => {
    const response = await api.get(`/api/v1/events/${id}/budget-summary`);
    return response.data;
  },

  // POST /api/v1/events/{eventId}/members/{userId}
  addMember: async (eventId, userId) => {
    const response = await api.post(`/api/v1/events/${eventId}/members/${userId}`);
    return response.data;
  },

  // DELETE /api/v1/events/{eventId}/members/{userId}
  removeMember: async (eventId, userId) => {
    const response = await api.delete(`/api/v1/events/${eventId}/members/${userId}`);
    return response.data;
  },

  // GET /api/v1/events/{eventId}/balances
  getEventBalances: async (eventId) => {
    const response = await api.get(`/api/v1/events/${eventId}/balances`);
    return response.data;
  },

  // GET /api/v1/events/{eventId}/settlements
  getEventSettlements: async (eventId) => {
    const response = await api.get(`/api/v1/events/${eventId}/settlements`);
    return response.data;
  },

  // POST /api/v1/events/{eventId}/settlements
  recordSettlement: async (eventId, settlementData) => {
    const response = await api.post(`/api/v1/events/${eventId}/settlements`, settlementData);
    return response.data;
  },

  // GET /api/v1/events/{eventId}/suggested-settlements
  getSuggestedSettlements: async (eventId) => {
    const response = await api.get(`/api/v1/events/${eventId}/suggested-settlements`);
    return response.data;
  },

  // POST /api/v1/settlements/event/{eventId}/remind
  sendSettlementReminders: async (eventId) => {
    const response = await api.post(`/api/v1/settlements/event/${eventId}/remind`);
    return response.data;
  },

  // POST /api/v1/events/{eventId}/invitations
  sendInvitation: async (eventId, inviteData) => {
    const response = await api.post(`/api/v1/events/${eventId}/invitations`, inviteData);
    return response.data;
  },

  // GET /api/v1/events/{eventId}/invitations
  getEventInvitations: async (eventId) => {
    const response = await api.get(`/api/v1/events/${eventId}/invitations`);
    return response.data;
  },

  // GET /api/v1/invitations/my
  getMyInvitations: async () => {
    const response = await api.get('/api/v1/invitations/my');
    return response.data;
  },

  // POST /api/v1/invitations/{token}/accept
  acceptInvitation: async (token) => {
    const response = await api.post(`/api/v1/invitations/${token}/accept`);
    return response.data;
  },

  // POST /api/v1/invitations/{token}/decline
  declineInvitation: async (token) => {
    const response = await api.post(`/api/v1/invitations/${token}/decline`);
    return response.data;
  },

  // GET /api/v1/events/{eventId}/audit-logs
  getEventAuditLogs: async (eventId) => {
    const response = await api.get(`/api/v1/events/${eventId}/audit-logs`);
    return response.data;
  },
};
