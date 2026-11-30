import { apiRequest } from './apiClient';

const item = (id) => '/employees/' + encodeURIComponent(id);
export const getEmployees = (options = {}) => apiRequest('/employees', options);
export const getEmployee = (id, options = {}) => apiRequest(item(id), options);
export const createEmployee = (data) => apiRequest('/employees', { method: 'POST', body: JSON.stringify(data) });
export const updateEmployee = (id, data) => apiRequest(item(id), { method: 'PUT', body: JSON.stringify(data) });
export const deactivateEmployee = (id) => apiRequest(item(id), { method: 'DELETE' });
