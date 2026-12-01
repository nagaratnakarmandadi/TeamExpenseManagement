import api from './api';

export const reportService = {
  // GET /api/v1/reports/summary
  getOrganizationSummary: async () => {
    const response = await api.get('/api/v1/reports/summary');
    return response.data;
  },
};
