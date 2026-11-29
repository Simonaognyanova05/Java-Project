import { apiRequest } from './apiClient';

const item = (id) => '/vehicles/' + encodeURIComponent(id);
export const getVehicles = (options = {}) => apiRequest('/vehicles', options);
export const getVehicle = (id, options = {}) => apiRequest(item(id), options);
export const createVehicle = (data) => apiRequest('/vehicles', { method: 'POST', body: JSON.stringify(data) });
export const updateVehicle = (id, data) => apiRequest(item(id), { method: 'PUT', body: JSON.stringify(data) });
export const deactivateVehicle = (id) => apiRequest(item(id), { method: 'DELETE' });
