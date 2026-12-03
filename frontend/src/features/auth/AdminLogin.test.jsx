import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import AppRoutes from '../../app/AppRoutes';
import { AuthProvider } from './AuthContext';
import { getSession, login, logout } from '../../services/authApi';

jest.mock('../../services/authApi');
jest.mock('../customers/CustomersPage', () => () => <h1>Клиенти</h1>);

const authenticated = { authenticated: true, username: 'admin' };
beforeEach(() => {
  jest.resetAllMocks();
  getSession.mockResolvedValue({ authenticated: false, username: null });
  login.mockResolvedValue(authenticated);
  logout.mockResolvedValue(null);
});

function renderPage(path = '/customers') {
  return render(<MemoryRouter initialEntries={[path]}><AuthProvider><AppRoutes /></AuthProvider></MemoryRouter>);
}

async function submitLogin() {
  userEvent.type(await screen.findByLabelText('Потребителско име'), 'admin');
  userEvent.type(screen.getByLabelText('Парола'), 'test-password');
  userEvent.click(screen.getByRole('button', { name: 'Влез', exact: true }));
}

test('requires login and returns to the requested management page', async () => {
  renderPage();
  expect(screen.queryByRole('heading', { name: 'Клиенти' })).not.toBeInTheDocument();
  await submitLogin();
  expect(await screen.findByRole('heading', { name: 'Клиенти' })).toBeInTheDocument();
  expect(login).toHaveBeenCalledWith('admin', 'test-password');
  expect(screen.getByRole('button', { name: 'Изход' })).toBeInTheDocument();
});

test('shows invalid credentials, preserves username and clears the password', async () => {
  login.mockRejectedValueOnce({ status: 401 });
  renderPage('/login');
  await submitLogin();
  expect(await screen.findByRole('alert')).toHaveTextContent('Грешно потребителско име или парола');
  expect(screen.getByLabelText('Потребителско име')).toHaveValue('admin');
  expect(screen.getByLabelText('Парола')).toHaveValue('');
});

test('a session check failure offers retry without rendering protected data', async () => {
  getSession.mockRejectedValueOnce(new Error('offline'));
  renderPage();
  expect(await screen.findByRole('alert')).toHaveTextContent('Не можем да проверим сесията');
  userEvent.click(screen.getByRole('button', { name: 'Опитай отново' }));
  expect(await screen.findByRole('heading', { name: 'Вход за администратор' })).toBeInTheDocument();
});

test('logs out on the server and redirects to login', async () => {
  getSession.mockResolvedValueOnce(authenticated);
  renderPage();
  userEvent.click(await screen.findByRole('button', { name: 'Изход' }));
  expect(await screen.findByRole('heading', { name: 'Вход за администратор' })).toBeInTheDocument();
  expect(logout).toHaveBeenCalledTimes(1);
});

test('failed logout stays on the page and allows a retry', async () => {
  getSession.mockResolvedValueOnce(authenticated);
  logout.mockRejectedValueOnce(new Error('offline'));
  renderPage();
  userEvent.click(await screen.findByRole('button', { name: 'Изход' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Изходът не успя');
  expect(screen.getByRole('heading', { name: 'Клиенти' })).toBeInTheDocument();
  userEvent.click(screen.getByRole('button', { name: 'Изход' }));
  expect(await screen.findByRole('heading', { name: 'Вход за администратор' })).toBeInTheDocument();
});

test('an expired session removes the protected layout', async () => {
  getSession.mockResolvedValueOnce(authenticated);
  renderPage();
  await screen.findByRole('heading', { name: 'Клиенти' });
  act(() => { window.dispatchEvent(new Event('auth:expired')); });
  expect(await screen.findByRole('heading', { name: 'Вход за администратор' })).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Клиенти' })).not.toBeInTheDocument();
});

test('public tracking remains usable without an authenticated session', async () => {
  renderPage('/tracking');
  expect(screen.getByLabelText('Tracking номер')).toBeInTheDocument();
  await waitFor(() => expect(getSession).toHaveBeenCalled());
  expect(screen.queryByRole('heading', { name: 'Вход за администратор' })).not.toBeInTheDocument();
});
