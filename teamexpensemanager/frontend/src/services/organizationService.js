import api from './api';

export const organizationService = {
  // GET /api/v1/organizations/current
  getCurrentOrganization: async () => {
    const response = await api.get('/api/v1/organizations/current');
    return response.data;
  },

  // PUT /api/v1/organizations/current
  updateCurrentOrganization: async (orgData) => {
    const response = await api.put('/api/v1/organizations/current', orgData);
    return response.data;
  },

  // GET /api/v1/currencies/rates
  getCurrencyRates: async (base = 'INR') => {
    const response = await api.get('/api/v1/currencies/rates', { params: { base } });
    return response.data;
  },
};
