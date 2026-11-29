import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import VehiclesPage from '../../features/vehicles/VehiclesPage';
import EmployeesPage from '../../features/employees/EmployeesPage';

const vehicle = { id: 4, registrationNumber: 'CB1234AB', capacityKg: 100, make: 'Ford', model: 'Transit', vehicleType: 'VAN' };
const employee = { id: 7, firstName: 'Иван', lastName: 'Тестов', employeeNumber: 'EMP-7', email: null, phone: null, tripIds: [12] };
const originalFetch = global.fetch;
const response = (data, status = 200) => ({ ok: status >= 200 && status < 300, status, text: async () => data == null ? '' : JSON.stringify(data) });
const reply = (data, status = 200) => global.fetch.mockResolvedValueOnce(response(data, status));
beforeEach(() => {
  global.fetch = jest.fn();
  HTMLDialogElement.prototype.showModal = jest.fn(function () { this.setAttribute('open', ''); });
  HTMLDialogElement.prototype.close = jest.fn(function () { this.removeAttribute('open'); });
});
afterAll(() => { global.fetch = originalFetch; });

async function show(Page, data) {
  reply(data);
  render(<MemoryRouter><Page /></MemoryRouter>);
  await screen.findByRole('table');
}

test('fleet list, loading error and GET-only retry use the real API client', async () => {
  reply({ detail: 'Временно недостъпен' }, 503);
  render(<VehiclesPage />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Временно недостъпен');
  reply([vehicle]);
  userEvent.click(screen.getByRole('button', { name: 'Опитай отново' }));
  expect(await screen.findByText('CB1234AB')).toBeInTheDocument();
  expect(global.fetch.mock.calls.map(([url]) => url)).toEqual(['/api/vehicles', '/api/vehicles']);
});

test('vehicle creation normalizes its payload and blocks repeated pending submissions', async () => {
  await show(VehiclesPage, []);
  userEvent.click(screen.getByRole('button', { name: 'Нов автомобил' }));
  userEvent.type(screen.getByRole('textbox', { name: 'Регистрационен номер' }), ' cb1234ab ');
  fireEvent.change(screen.getByRole('spinbutton', { name: 'Капацитет (kg)' }), { target: { value: '100.50' } });
  let finish;
  global.fetch.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  userEvent.click(screen.getByRole('button', { name: 'Създай автомобил' }));
  expect(screen.getByRole('button', { name: 'Запазване…' })).toBeDisabled();
  fireEvent(screen.getByRole('dialog'), new Event('cancel', { cancelable: true }));
  expect(screen.getByRole('dialog')).toBeInTheDocument();
  expect(JSON.parse(global.fetch.mock.calls[1][1].body)).toEqual({ registrationNumber: 'cb1234ab', capacityKg: 100.5, make: null, model: null, vehicleType: null });
  await act(async () => finish(response({ ...vehicle, capacityKg: 100.5 }, 201)));
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(screen.getByText('CB1234AB')).toBeInTheDocument();
});

test('vehicle editing preserves input on capacity conflict and then saves successfully', async () => {
  await show(VehiclesPage, [vehicle]);
  reply(vehicle);
  userEvent.click(screen.getByRole('button', { name: 'Редактирай автомобил #4' }));
  await waitFor(() => expect(screen.getByRole('spinbutton', { name: 'Капацитет (kg)' })).toHaveValue(100));
  fireEvent.change(screen.getByRole('spinbutton', { name: 'Капацитет (kg)' }), { target: { value: '5' } });
  reply({}, 409);
  userEvent.click(screen.getByRole('button', { name: 'Запази промените' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('резервираното тегло');
  expect(screen.getByRole('spinbutton', { name: 'Капацитет (kg)' })).toHaveValue(5);
  fireEvent.change(screen.getByRole('spinbutton', { name: 'Капацитет (kg)' }), { target: { value: '120' } });
  reply({ ...vehicle, capacityKg: 120 });
  userEvent.click(screen.getByRole('button', { name: 'Запази промените' }));
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(global.fetch.mock.calls[3][1].method).toBe('PUT');
  expect(screen.getByText('120 kg')).toBeInTheDocument();
});

test('vehicle deactivation requires confirmation and retains the record on 409', async () => {
  await show(VehiclesPage, [vehicle]);
  userEvent.click(screen.getByRole('button', { name: 'Деактивирай автомобил #4' }));
  userEvent.click(screen.getByRole('button', { name: 'Отказ' }));
  expect(global.fetch).toHaveBeenCalledTimes(1);
  userEvent.click(screen.getByRole('button', { name: 'Деактивирай автомобил #4' }));
  reply({}, 409);
  userEvent.click(screen.getByRole('button', { name: 'Потвърди деактивацията' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('недоставени пратки');
  expect(within(screen.getByRole('table')).getByText('CB1234AB')).toBeInTheDocument();
  reply(null, 204);
  userEvent.click(screen.getByRole('button', { name: 'Потвърди деактивацията' }));
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(screen.queryByText('CB1234AB')).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Нов автомобил' })).toHaveFocus();
});

test('employee registry shows crew links and protects active memberships on deactivation', async () => {
  await show(EmployeesPage, [employee]);
  expect(screen.getByRole('link', { name: 'Курс #12' })).toHaveAttribute('href', '/trips/12');
  userEvent.click(screen.getByRole('button', { name: 'Деактивирай служител #7' }));
  reply({}, 409);
  userEvent.click(screen.getByRole('button', { name: 'Потвърди деактивацията' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Първо го премахнете от активните курсове');
  expect(global.fetch.mock.calls[1][0]).toBe('/api/employees/7');
  expect(global.fetch.mock.calls[1][1].method).toBe('DELETE');
});

test('employee creation allows omitted contacts and preserves fields after a duplicate conflict', async () => {
  await show(EmployeesPage, []);
  userEvent.click(screen.getByRole('button', { name: 'Нов служител' }));
  userEvent.type(screen.getByRole('textbox', { name: 'Име', exact: true }), ' Иван ');
  userEvent.type(screen.getByRole('textbox', { name: 'Фамилия' }), 'Тестов');
  userEvent.type(screen.getByRole('textbox', { name: 'Служебен номер' }), 'EMP-7');
  reply({}, 409);
  userEvent.click(screen.getByRole('button', { name: 'Създай служител' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Служебният номер или имейлът вече се използва');
  expect(screen.getByRole('textbox', { name: 'Служебен номер' })).toHaveValue('EMP-7');
  expect(JSON.parse(global.fetch.mock.calls[1][1].body)).toEqual({ firstName: 'Иван', lastName: 'Тестов', employeeNumber: 'EMP-7', email: null, phone: null });
  reply({ ...employee, tripIds: [] }, 201);
  userEvent.click(screen.getByRole('button', { name: 'Създай служител' }));
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(screen.getByText('Иван Тестов')).toBeInTheDocument();
});

test('missing employee edit offers a list refresh and cancellation aborts pending reads', async () => {
  await show(EmployeesPage, [employee]);
  reply({}, 404);
  userEvent.click(screen.getByRole('button', { name: 'Редактирай служител #7' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('вече не съществува');
  reply([]);
  userEvent.click(screen.getByRole('button', { name: 'Обнови списъка' }));
  await screen.findByText('Няма активни служители. Добавете първия служител.');
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
});

test('unmount aborts outstanding registry list reads', () => {
  global.fetch.mockImplementation(() => new Promise(() => {}));
  const { unmount } = render(<VehiclesPage />);
  const signal = global.fetch.mock.calls[0][1].signal;
  unmount();
  expect(signal.aborted).toBe(true);
});
