import api from './api';

export const authService = {
  // POST /api/auth/login
  login: async (email, password) => {
    const response = await api.post('/api/auth/login', { email, password });
    if (response.data?.token) {
      localStorage.setItem('auth_token', response.data.token);
      if (response.data.refreshToken) {
        localStorage.setItem('auth_refresh_token', response.data.refreshToken);
      }
      localStorage.setItem('auth_user', JSON.stringify(response.data));
    }
    return response.data;
  },

  // POST /api/auth/register (switches active browser session)
  register: async (userData) => {
    const response = await api.post('/api/auth/register', userData);
    if (response.data?.token) {
      localStorage.setItem('auth_token', response.data.token);
      if (response.data.refreshToken) {
        localStorage.setItem('auth_refresh_token', response.data.refreshToken);
      }
      localStorage.setItem('auth_user', JSON.stringify(response.data));
    }
    return response.data;
  },

  // POST /api/auth/register by Admin without replacing current session token
  registerMemberByAdmin: async (userData) => {
    const response = await api.post('/api/auth/register', userData);
    return response.data;
  },

  // POST /api/auth/logout
  logout: async (allDevices = false) => {
    const refreshToken = localStorage.getItem('auth_refresh_token');
    try {
      await api.post('/api/auth/logout', { refreshToken, allDevices });
    } catch {
      // Clear local session regardless of network errors
    }
    localStorage.removeItem('auth_token');
    localStorage.removeItem('auth_refresh_token');
    localStorage.removeItem('auth_user');
    window.location.hash = '#/login';
  },

  // POST /api/auth/logout-all
  logoutAll: async () => {
    await api.post('/api/auth/logout-all');
    localStorage.removeItem('auth_token');
    localStorage.removeItem('auth_refresh_token');
    localStorage.removeItem('auth_user');
    window.location.hash = '#/login';
  },

  // Get current stored user
  getUser: () => {
    const userStr = localStorage.getItem('auth_user');
    if (userStr) {
      try {
        return JSON.parse(userStr);
      } catch {
        return null;
      }
    }
    return null;
  },

  // Check if authenticated
  isAuthenticated: () => {
    const token = localStorage.getItem('auth_token');
    return !!token && token !== 'undefined' && token !== 'null' && token.trim() !== '';
  },

  // GET /api/auth/me
  getMe: async () => {
    const response = await api.get('/api/auth/me');
    if (response.data) {
      localStorage.setItem('auth_user', JSON.stringify(response.data));
    }
    return response.data;
  },

  // POST /api/auth/change-password
  changePassword: async (currentPassword, newPassword) => {
    const response = await api.post('/api/auth/change-password', { currentPassword, newPassword });
    return response.data;
  },

  // GET /api/auth/oauth/config
  getOAuthConfig: async () => {
    const response = await api.get('/api/auth/oauth/config');
    return response.data;
  },

  // POST /api/auth/oauth/google
  loginWithGoogle: async (idToken, organizationName = null, inviteCode = null) => {
    const response = await api.post('/api/auth/oauth/google', {
      idToken,
      organizationName,
      inviteCode,
    });
    if (response.data?.token) {
      localStorage.setItem('auth_token', response.data.token);
      if (response.data.refreshToken) {
        localStorage.setItem('auth_refresh_token', response.data.refreshToken);
      }
      localStorage.setItem('auth_user', JSON.stringify(response.data));
    }
    return response.data;
  },
};
