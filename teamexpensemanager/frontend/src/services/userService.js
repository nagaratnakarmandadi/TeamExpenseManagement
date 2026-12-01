import api from './api';

export const userService = {
  // GET /api/users/getUsersList
  getAllUsers: async () => {
    const response = await api.get('/api/users/getUsersList');
    return response.data;
  },

  // GET /api/users/getUser/{id}
  getUserById: async (id) => {
    const response = await api.get(`/api/users/getUser/${id}`);
    return response.data;
  },

  // POST /api/users/createUser
  createUser: async (userData) => {
    const response = await api.post('/api/users/createUser', userData);
    return response.data;
  },

  // GET /api/users/me/profile
  getMyProfile: async () => {
    const response = await api.get('/api/users/me/profile');
    return response.data;
  },

  // PUT /api/users/me/profile
  updateMyProfile: async (profileData) => {
    const response = await api.put('/api/users/me/profile', profileData);
    return response.data;
  },

  // PUT /api/users/{id}/profile
  updateUserProfile: async (id, profileData) => {
    const response = await api.put(`/api/users/${id}/profile`, profileData);
    return response.data;
  },

  // DELETE /api/users/deleteUser/{id}
  deleteUser: async (id) => {
    const response = await api.delete(`/api/users/deleteUser/${id}`);
    return response.data;
  },
};
