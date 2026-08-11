import axios from 'axios';
import router from '../router';

const api = axios.create({
  baseURL: 'http://127.0.0.1:8085',
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json'
  }
});

api.interceptors.request.use(config => {
  const token = localStorage.getItem('admin_token');
  if (token) {
    config.headers['Authorization'] = `Bearer ${token}`;
  }
  return config;
}, error => {
  return Promise.reject(error);
});

api.interceptors.response.use(response => {
  return response;
}, error => {
  if (error.response && error.response.status === 401) {
    localStorage.removeItem('admin_token');
    if (router.currentRoute.value.path !== '/login') {
      router.push('/login');
    }
  }
  return Promise.reject(error);
});

export default api;
