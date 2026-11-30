import { apiRequest } from './apiClient';

export const createShipment = (shipment, options = {}) => apiRequest('/shipments', {
  ...options,
  method: 'POST',
  body: JSON.stringify(shipment),
});

export const getShipment = (id) => apiRequest(`/shipments/${id}`);
export const getShipments = ({ page = 0, size = 20, trackingNumber = '', status = '' } = {}, options = {}) => {
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  if (trackingNumber.trim()) query.set('trackingNumber', trackingNumber.trim());
  if (status) query.set('status', status);
  return apiRequest('/shipments?' + query.toString(), options);
};
export const getShipmentHistory = (id) => apiRequest(`/shipments/${id}/history`);
export const assignShipmentToTrip = (id, tripId, expectedVersion) => apiRequest(`/shipments/${id}/trip`, {
  method: 'PUT',
  body: JSON.stringify({ tripId: Number(tripId), expectedVersion }),
});
export const getOverdueShipments = (page = 0, size = 20) =>
  apiRequest(`/shipments/overdue?page=${page}&size=${size}`);
