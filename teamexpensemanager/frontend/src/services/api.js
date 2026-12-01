import axios from 'axios';

// Create Axios instance with default configuration
const api = axios.create({
  baseURL: '',
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 10000,
});

let pendingRefreshPromise = null;

function clearSessionAndRedirect() {
  localStorage.removeItem('auth_token');
  localStorage.removeItem('auth_refresh_token');
  localStorage.removeItem('auth_user');
  if (!window.location.hash.includes('/login') && !window.location.pathname.includes('/login')) {
    window.location.hash = '#/login';
  }
}

// Request interceptor to automatically attach JWT Bearer token
api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('auth_token');
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// Response interceptor for silent refresh rotation, centralized error extraction, and 401 handling
api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config || {};
    const requestUrl = originalRequest.url || '';
    const isAuthMutation =
      requestUrl.includes('/api/auth/login') ||
      requestUrl.includes('/api/auth/register') ||
      requestUrl.includes('/api/auth/refresh') ||
      requestUrl.includes('/api/auth/logout');

    if (error.response?.status === 401 && !originalRequest._retry && !isAuthMutation) {
      const refreshToken = localStorage.getItem('auth_refresh_token');
      if (refreshToken) {
        originalRequest._retry = true;
        try {
          if (!pendingRefreshPromise) {
            pendingRefreshPromise = axios
              .post('/api/auth/refresh', { refreshToken })
              .finally(() => {
                pendingRefreshPromise = null;
              });
          }
          const refreshRes = await pendingRefreshPromise;
          const payload = refreshRes.data;
          if (payload?.token) {
            localStorage.setItem('auth_token', payload.token);
            if (payload.refreshToken) {
              localStorage.setItem('auth_refresh_token', payload.refreshToken);
            }
            localStorage.setItem('auth_user', JSON.stringify(payload));
            originalRequest.headers = originalRequest.headers || {};
            originalRequest.headers.Authorization = `Bearer ${payload.token}`;
            return api(originalRequest);
          }
        } catch {
          // Refresh failed or revoked; fall through to clear session
        }
      }
    }

    let message = 'An unexpected error occurred';
    if (error.response) {
      if (error.response.status === 401) {
        clearSessionAndRedirect();
        message = 'Session expired or unauthorized. Please sign in again.';
      } else {
        message = error.response.data?.message || error.response.data?.error || `Server error (${error.response.status})`;
      }
    } else if (error.request) {
      message = 'Cannot connect to backend server. Please make sure Spring Boot is running on port 9191.';
    } else {
      message = error.message;
    }
    return Promise.reject(new Error(message));
  }
);

export default api;
