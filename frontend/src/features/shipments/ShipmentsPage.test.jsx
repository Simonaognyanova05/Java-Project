import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import ShipmentsPage from './ShipmentsPage';
import { getShipments } from '../../services/shipmentApi';

const originalFetch = global.fetch;
beforeEach(() => { global.fetch = jest.fn(); });
afterAll(() => { global.fetch = originalFetch; });
const records = [3, 2, 1].map((id) => ({ id, trackingNumber: 'tracking-' + id, recipientName: 'Получател ' + id,
  status: 'CREATED', weightKg: 10, tripId: id === 3 ? 7 : null, expectedDeliveryAt: '2030-01-01T12:00:00Z' }));
const result = (content = records, extra = {}) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: content.length ? 1 : 0, ...extra });
function reply(data, status = 200) {
  global.fetch.mockResolvedValueOnce({ ok: status >= 200 && status < 300, status, text: async () => JSON.stringify(data) });
}
function show() { return render(<MemoryRouter><ShipmentsPage /></MemoryRouter>); }

test('shows all three saved shipments, totals and links to details and trips', async () => {
  reply(result()); show();
  const table = await screen.findByRole('table', { name: 'Списък с пратки' });
  expect(within(table).getAllByRole('row')).toHaveLength(4);
  expect(screen.getByRole('status')).toHaveTextContent('Общо пратки: 3');
  expect(screen.getByRole('link', { name: 'tracking-3' })).toHaveAttribute('href', '/shipments/3');
  expect(screen.getByRole('link', { name: 'Курс #7' })).toHaveAttribute('href', '/trips/7');
  expect(screen.getByRole('link', { name: 'Нова пратка' })).toHaveAttribute('href', '/shipments/new');
  expect(global.fetch.mock.calls[0][0]).toBe('/api/shipments?page=0&size=20');
});

test('pagination and combined filters reset to the first page and can be cleared', async () => {
  reply(result([records[0]], { totalElements: 21, totalPages: 2 })); show();
  await screen.findByRole('table');
  reply(result([records[1]], { page: 1, totalElements: 21, totalPages: 2 }));
  userEvent.click(screen.getByRole('button', { name: 'Следваща →' }));
  await screen.findByRole('link', { name: 'tracking-2' });
  expect(global.fetch.mock.calls[1][0]).toContain('page=1');
  userEvent.type(screen.getByRole('searchbox', { name: 'Tracking номер' }), ' tracking-3 ');
  userEvent.selectOptions(screen.getByRole('combobox', { name: 'Статус' }), 'DELIVERED');
  reply(result([]));
  userEvent.click(screen.getByRole('button', { name: 'Търси' }));
  await screen.findByText('Няма пратки по избраните филтри.');
  expect(global.fetch.mock.calls[2][0]).toBe('/api/shipments?page=0&size=20&trackingNumber=tracking-3&status=DELIVERED');
  reply(result());
  userEvent.click(screen.getByRole('button', { name: 'Изчисти' }));
  await screen.findByRole('link', { name: 'tracking-3' });
  expect(screen.getByRole('searchbox')).toHaveValue('');
  expect(screen.getByRole('status')).toHaveTextContent('Общо пратки: 3');
});

test('empty database has a useful message and disabled page controls', async () => {
  reply(result([])); show();
  await screen.findByText('Все още няма пратки. Създайте първата пратка.');
  expect(screen.getByRole('button', { name: '← Предишна' })).toBeDisabled();
  expect(screen.getByRole('button', { name: 'Следваща →' })).toBeDisabled();
});

test('failed list loading can be retried without submitting a mutation', async () => {
  reply({ detail: 'Временно недостъпен' }, 503); show();
  expect(await screen.findByRole('alert')).toHaveTextContent('Временно недостъпен');
  reply(result());
  userEvent.click(screen.getByRole('button', { name: 'Опитай отново' }));
  await screen.findByRole('table');
  expect(global.fetch.mock.calls).toHaveLength(2);
  expect(global.fetch.mock.calls.every(([, options]) => options.method == null)).toBe(true);
});

test('unmount aborts pending list requests', () => {
  global.fetch.mockImplementation(() => new Promise(() => {}));
  const { unmount } = show();
  const signal = global.fetch.mock.calls[0][1].signal;
  unmount();
  expect(signal.aborted).toBe(true);
});

test('shipment listing service encodes filters and forwards cancellation', async () => {
  reply(result([]));
  const controller = new AbortController();
  await getShipments({ trackingNumber: ' a+b% ', status: 'ACCEPTED' }, { signal: controller.signal });
  expect(global.fetch.mock.calls[0][0]).toBe('/api/shipments?page=0&size=20&trackingNumber=a%2Bb%25&status=ACCEPTED');
  expect(global.fetch.mock.calls[0][1].signal).toBe(controller.signal);
});
