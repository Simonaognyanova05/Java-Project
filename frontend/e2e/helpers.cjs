const { test: base, expect } = require('@playwright/test');
const { randomUUID } = require('node:crypto');
const { createAdminRequest } = require('./auth.cjs');

const test = base.extend({
  browserAdmin: [true, { option: true }],
  request: async ({ baseURL }, use) => {
    const context = await createAdminRequest(baseURL);
    try { await use(context); } finally { await context.dispose(); }
  },
  fixture: async ({ request }, use) => {
    const response = await request.post('/__e2e/fixtures');
    expect(response.ok(), await response.text()).toBeTruthy();
    await use(await response.json());
  },
  page: async ({ page, request, browserAdmin }, use) => {
    if (browserAdmin) await page.context().addCookies((await request.storageState()).cookies);
    const errors = [];
    page.on('pageerror', (error) => errors.push(error.message));
    await use(page);
    expect(errors, 'Uncaught browser exceptions').toEqual([]);
  },
});

const unique = () => randomUUID().slice(0, 12);
const shipmentBody = (customerId, weightKg = 10) => ({
  customerId, recipientName: 'Мария E2E', deliveryAddress: 'Виена, Тестова 1', weightKg,
  expectedDeliveryAt: new Date(Date.now() + 7 * 86400000).toISOString(),
});
const tripBody = (vehicleId, extra = {}) => ({ origin: 'София E2E', destination: 'Виена E2E',
  departureAt: '2030-01-01T08:00:00Z', expectedArrivalAt: '2030-01-02T08:00:00Z', vehicleId, ...extra });

async function createShipment(request, customerId, weightKg = 10) {
  const response = await request.post('/api/shipments', { data: shipmentBody(customerId, weightKg) });
  expect(response.status(), await response.text()).toBe(201);
  return response.json();
}
async function createTrip(request, vehicleId, extra = {}) {
  const response = await request.post('/api/trips', { data: tripBody(vehicleId, extra) });
  expect(response.status(), await response.text()).toBe(201);
  return response.json();
}
async function navigate(page, name) {
  let navigation = page.getByRole('navigation', { name: 'Основна навигация' });
  if (!await navigation.isVisible()) {
    await page.getByRole('button', { name: 'Отвори навигацията' }).click();
    navigation = page.getByRole('dialog', { name: 'Основно меню' });
  }
  const link = navigation.getByRole('link', { name, exact: true });
  const href = await link.getAttribute('href');
  await link.click();
  await expect(page).toHaveURL((url) => url.pathname === new URL(href, page.url()).pathname);
}
module.exports = { test, expect, unique, shipmentBody, tripBody, createShipment, createTrip, navigate };
