import { apiRequest } from './apiClient';

export const getPublicTracking = (trackingNumber, options = {}) =>
  apiRequest(`/tracking/${encodeURIComponent(trackingNumber)}`, options);
