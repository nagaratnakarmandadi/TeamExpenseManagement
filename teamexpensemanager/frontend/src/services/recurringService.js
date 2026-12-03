import api from './api';

export const recurringService = {
  getAll: async () => {
    const response = await api.get('/api/v1/recurring-expenses');
    return response.data;
  },

  getByEvent: async (eventId) => {
    const response = await api.get(`/api/v1/recurring-expenses/event/${eventId}`);
    return response.data;
  },

  create: async (payload) => {
    const response = await api.post('/api/v1/recurring-expenses', payload);
    return response.data;
  },

  toggle: async (id) => {
    const response = await api.patch(`/api/v1/recurring-expenses/${id}/toggle`);
    return response.data;
  },

  runNow: async (id) => {
    const response = await api.post(`/api/v1/recurring-expenses/${id}/run-now`);
    return response.data;
  },

  remove: async (id) => {
    await api.delete(`/api/v1/recurring-expenses/${id}`);
  },
};
