import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import AppRoutes from '../../app/AppRoutes';
import { getPublicTracking } from '../../services/trackingApi';

jest.mock('../../services/trackingApi');

const shipment = {
  trackingNumber: 'test-number', status: 'IN_TRANSIT',
  createdAt: '2026-11-29T10:00:00Z', expectedDeliveryAt: '2026-12-05T10:00:00Z',
  history: [{ previousStatus: null, newStatus: 'CREATED', occurredAt: '2026-11-29T10:00:00Z' }],
};

function renderPage(path = '/tracking/test-number') {
  return render(<MemoryRouter initialEntries={[path]}><AppRoutes /></MemoryRouter>);
}

beforeEach(() => {
  getPublicTracking.mockReset();
  getPublicTracking.mockResolvedValue(shipment);
});

test('opens a public tracking link without the dispatch navigation', async () => {
  renderPage();
  expect(await screen.findByText('Пратката пътува към своята дестинация.')).toBeInTheDocument();
  expect(screen.getByText('test-number')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'История на пратката' })).toBeInTheDocument();
  expect(screen.getByText('Очаквана доставка')).toBeInTheDocument();
  expect(screen.queryByRole('navigation', { name: 'Основна навигация' })).not.toBeInTheDocument();
  expect(screen.queryByText('Разпределяне към курс')).not.toBeInTheDocument();
  expect(document.title).toBe('Проследяване на пратка · Smart Shipment Tracking');
});

test('searches by a trimmed tracking number from the public landing page', async () => {
  renderPage('/tracking');
  expect(getPublicTracking).not.toHaveBeenCalled();
  userEvent.type(screen.getByLabelText('Tracking номер'), ' test-number ');
  userEvent.click(screen.getByRole('button', { name: 'Проследи' }));
  expect(await screen.findByText('Пратката пътува към своята дестинация.')).toBeInTheDocument();
  expect(getPublicTracking).toHaveBeenCalledWith('test-number', expect.objectContaining({ signal: expect.anything() }));
});

test('refreshes the status and history from the server', async () => {
  renderPage();
  await screen.findByText('Пратката пътува към своята дестинация.');
  getPublicTracking.mockResolvedValueOnce({ ...shipment, status: 'DELIVERED', history: [] });
  userEvent.click(screen.getByRole('button', { name: 'Обнови' }));
  expect(await screen.findByText('Пратката е доставена.')).toBeInTheDocument();
  expect(screen.getByText('Все още няма събития в историята.')).toBeInTheDocument();
});

test.each([404, 500, 0])('handles error %s and allows a retry', async (status) => {
  getPublicTracking.mockRejectedValueOnce({ status, message: 'Internal error' });
  renderPage();
  const alert = await screen.findByRole('alert');
  expect(alert).toHaveTextContent(status === 404 ? 'Не е намерена пратка' : 'временно не е достъпно');
  expect(alert).not.toHaveTextContent('Internal error');
  userEvent.click(screen.getByRole('button', { name: 'Опитай отново' }));
  expect(await screen.findByText('Пратката пътува към своята дестинация.')).toBeInTheDocument();
});

test('cancels a pending read when returning to the tracking landing page', async () => {
  let resolveFirst;
  getPublicTracking.mockImplementationOnce(() => new Promise((resolve) => { resolveFirst = resolve; }));
  renderPage();
  await screen.findByRole('status');
  const firstSignal = getPublicTracking.mock.calls[0][1].signal;
  userEvent.click(screen.getByRole('link', { name: 'Smart Shipment Tracking' }));
  await waitFor(() => expect(firstSignal.aborted).toBe(true));
  await act(async () => { resolveFirst(shipment); });
  expect(screen.queryByText('Пратката пътува към своята дестинация.')).not.toBeInTheDocument();
});

test('rejects an oversized tracking number without a request', async () => {
  renderPage('/tracking/' + 'a'.repeat(37));
  expect(await screen.findByRole('alert')).toHaveTextContent('Невалиден tracking номер');
  expect(getPublicTracking).not.toHaveBeenCalled();
});
