import { apiRequest } from './apiClient';

export const getSession = (options = {}) => apiRequest('/auth/session', options);

export async function login(username, password) {
  await getSession();
  await apiRequest('/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ username, password }).toString(),
  });
  return getSession();
}

export async function logout() {
  await apiRequest('/auth/logout', { method: 'POST' });
}
