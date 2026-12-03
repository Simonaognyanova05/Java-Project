const { test, expect, unique, createTrip, createShipment, tripBody, navigate } = require('./helpers.cjs');

test.describe('anonymous tracking', () => {
test.use({ browserAdmin: false });
test('public tracking opens the QR destination, refreshes and supports manual search', async ({ page, request, fixture }) => {
  const qr = await request.get(`/api/shipments/${fixture.shipment.id}/qr-code`);
  const decoded = await request.post('/__e2e/decode-qr', {
    data: await qr.body(), headers: { 'Content-Type': 'image/png' },
  });
  const { text } = await decoded.json();
  await page.goto(text);
  await expect(page.getByText(fixture.shipment.trackingNumber, { exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'История на пратката' })).toBeVisible();
  await expect(page.getByRole('navigation', { name: 'Основна навигация' })).toHaveCount(0);
  const shipment = await (await request.get(`/api/shipments/${fixture.shipment.id}`)).json();
  const accepted = await request.patch(`/api/shipments/${shipment.id}/status`, {
    data: { status: 'ACCEPTED', employeeId: fixture.employeeId, expectedVersion: shipment.version },
  });
  expect(accepted.status()).toBe(200);
  await page.getByRole('button', { name: 'Обнови', exact: true }).click();
  await expect(page.getByText('Пратката е приета и се подготвя за транспорт.')).toBeVisible();
  await page.reload();
  await expect(page.getByText('Пратката е приета и се подготвя за транспорт.')).toBeVisible();
  const body = await page.locator('body').innerText();
  expect(body).not.toContain('Мария E2E');
  expect(body).not.toContain(fixture.customer.email);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await page.getByRole('link', { name: 'Smart Shipment Tracking' }).click();
  await page.getByLabel('Tracking номер').fill(fixture.shipment.trackingNumber);
  await page.getByRole('button', { name: 'Проследи', exact: true }).click();
  await expect(page.getByText(fixture.shipment.trackingNumber, { exact: true })).toBeVisible();
});

test('public tracking recovers from missing numbers and temporary server errors', async ({ page, fixture }) => {
  await page.goto('/tracking/missing');
  await expect(page.getByRole('alert')).toContainText('Не е намерена пратка');
  await page.route('**/api/tracking/' + fixture.shipment.trackingNumber,
    (route) => route.fulfill({ status: 503, contentType: 'application/json', body: '{}' }));
  await page.getByLabel('Tracking номер').fill(fixture.shipment.trackingNumber);
  await page.getByRole('button', { name: 'Проследи', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('временно не е достъпно');
  await page.unroute('**/api/tracking/' + fixture.shipment.trackingNumber);
  await page.getByRole('button', { name: 'Опитай отново' }).click();
  await expect(page.getByText(fixture.shipment.trackingNumber, { exact: true })).toBeVisible();
});

});

test.describe('admin authentication', () => {
  test.use({ browserAdmin: false });

  test('admin login protects direct links, supports writes and revokes the session on logout', async ({ page }) => {
    await page.goto('/customers');
    await expect(page.getByRole('heading', { name: 'Вход за администратор' })).toBeVisible();
    await expect(page).toHaveURL(/\/login$/);
    await page.getByLabel('Потребителско име').fill('e2e-admin');
    await page.getByLabel('Парола', { exact: true }).fill('wrong');
    await page.getByRole('button', { name: 'Влез', exact: true }).click();
    await expect(page.getByRole('alert')).toContainText('Грешно потребителско име или парола');
    await expect(page.getByLabel('Парола', { exact: true })).toHaveValue('');
    await page.getByLabel('Парола', { exact: true }).fill('test-admin-password');
    await page.getByLabel('Парола', { exact: true }).press('Enter');
    await expect(page.getByRole('heading', { name: 'Клиенти', exact: true })).toBeVisible();
    await expect(page).toHaveURL(/\/customers$/);
    const cookie = (await page.context().cookies()).find((item) => item.name === 'JSESSIONID');
    expect(cookie.httpOnly).toBe(true);
    await page.reload();
    await page.getByRole('button', { name: 'Нов клиент', exact: true }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Име', { exact: false }).first().fill('Админ');
    await dialog.getByLabel('Фамилия').fill('Login');
    const email = unique() + '@example.com';
    await dialog.getByLabel('Имейл').fill(email);
    await dialog.getByLabel('Телефон').fill('+359888123456');
    await dialog.getByRole('button', { name: 'Създай клиент' }).click();
    await expect(page.getByRole('row').filter({ hasText: email })).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
    await page.getByRole('button', { name: 'Изход', exact: true }).click();
    await expect(page.getByRole('heading', { name: 'Вход за администратор' })).toBeVisible();
    expect((await page.request.get('/api/customers')).status()).toBe(401);
    // Login must also work after logout has cleared the CSRF cookie.
    await page.getByLabel('Потребителско име').fill('e2e-admin');
    await page.getByLabel('Парола', { exact: true }).fill('test-admin-password');
    await page.getByRole('button', { name: 'Влез', exact: true }).click();
    await expect(page.getByRole('heading', { name: 'Клиенти', exact: true })).toBeVisible();
  });

  test('expired sessions return to login while public tracking stays accessible', async ({ page }) => {
    await page.goto('/login');
    await page.getByLabel('Потребителско име').fill('e2e-admin');
    await page.getByLabel('Парола', { exact: true }).fill('test-admin-password');
    await page.getByRole('button', { name: 'Влез', exact: true }).click();
    await expect(page.getByRole('heading', { name: 'Обзор', exact: true })).toBeVisible();
    await page.context().clearCookies({ name: 'JSESSIONID' });
    await page.reload();
    await expect(page.getByRole('heading', { name: 'Вход за администратор' })).toBeVisible();
    await page.getByRole('link', { name: 'Проследете пратка без вход →' }).click();
    await expect(page.getByLabel('Tracking номер')).toBeVisible();
    expect((await page.request.get('/api/tracking/missing')).status()).toBe(404);
    expect((await page.request.post('/api/shipments', { data: {} })).status()).toBe(403);
  });
});

test('all navigation routes, shared layout and unknown-route recovery', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Обзор', exact: true })).toBeVisible();
  for (const [label, heading] of [['Клиенти', 'Клиенти'], ['Курсове', 'Курсове'], ['Пратки', 'Пратки'],
    ['Екипаж', 'Екипаж'], ['Автопарк', 'Автопарк']]) {
    await navigate(page, label);
    await expect(page.getByRole('heading', { name: heading, exact: true })).toBeVisible();
    await expect(page.getByRole('main')).toHaveCount(1);
  }
  await page.goto('/missing/e2e');
  await page.getByRole('link', { name: 'Към обзора →' }).click();
  await expect(page).toHaveURL(/\/dashboard$/);
});

test('customer creation, persisted edit, cancel and confirmed deletion', async ({ page, request }) => {
  const suffix = unique();
  const email = suffix + '@example.com';
  await page.goto('/customers');
  await page.getByRole('button', { name: 'Нов клиент', exact: true }).click();
  let dialog = page.getByRole('dialog');
  await dialog.getByLabel('Име', { exact: false }).first().fill('Елена');
  await dialog.getByLabel('Фамилия').fill(suffix);
  await dialog.getByLabel('Имейл').fill(email);
  await dialog.getByLabel('Телефон').fill('+359888123456');
  const response = page.waitForResponse((r) => r.url().endsWith('/api/customers') && r.request().method() === 'POST');
  await dialog.getByRole('button', { name: 'Създай клиент' }).click();
  const created = await (await response).json();
  await expect(page.getByRole('row').filter({ hasText: email })).toBeVisible();
  await page.reload();
  await page.getByRole('button', { name: 'Редактирай Елена ' + suffix, exact: true }).click();
  dialog = page.getByRole('dialog');
  await expect(dialog.getByLabel('Телефон')).toHaveValue('+359888123456');
  await dialog.getByLabel('Телефон').fill('+359899111222');
  await dialog.getByRole('button', { name: 'Запази промените' }).click();
  await expect(page.getByRole('row').filter({ hasText: email })).toContainText('+359899111222');
  expect((await (await request.get(`/api/customers/${created.id}`)).json()).phone).toBe('+359899111222');
  await page.getByRole('button', { name: 'Изтрий Елена ' + suffix, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Отказ', exact: true }).click();
  await expect(page.getByRole('row').filter({ hasText: email })).toBeVisible();
  await page.getByRole('button', { name: 'Изтрий Елена ' + suffix, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Изтрий клиента' }).click();
  await expect(page.getByRole('row').filter({ hasText: email })).toHaveCount(0);
  expect((await request.get(`/api/customers/${created.id}`)).status()).toBe(404);
});

test('duplicate customer email is shown without closing the form', async ({ page, fixture }) => {
  await page.goto('/customers');
  await page.getByRole('button', { name: 'Нов клиент', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await dialog.locator('[name=firstName]').fill('Дублиран');
  await dialog.getByLabel('Фамилия').fill('Клиент');
  await dialog.getByLabel('Имейл').fill(fixture.customer.email);
  await dialog.getByRole('button', { name: 'Създай клиент' }).click();
  await expect(dialog.getByRole('alert').filter({ hasText: 'Вече съществува' })).toBeVisible();
  await expect(dialog.getByLabel('Имейл')).toHaveValue(fixture.customer.email);
});

test('trip creation, schedule validation, edit and deactivation persist', async ({ page, request, fixture }) => {
  await page.goto('/trips');
  await page.getByRole('button', { name: 'Нов курс', exact: true }).click();
  let dialog = page.getByRole('dialog');
  await dialog.getByLabel('Начална точка').fill('Бургас E2E');
  await dialog.getByLabel('Крайна точка').fill('Прага E2E');
  await dialog.getByLabel('Тръгване', { exact: false }).fill('2030-01-02T10:00');
  await dialog.getByLabel('Очаквано пристигане', { exact: false }).fill('2030-01-01T10:00');
  await dialog.getByLabel('Превозно средство (ID)', { exact: false }).fill(String(fixture.vehicleId));
  await dialog.getByRole('button', { name: 'Създай курс' }).click();
  await expect(dialog.getByText('Пристигането трябва да е след тръгването.')).toBeVisible();
  await dialog.getByLabel('Очаквано пристигане', { exact: false }).fill('2030-01-03T10:00');
  const response = page.waitForResponse((r) => r.url().endsWith('/api/trips') && r.request().method() === 'POST');
  await dialog.getByRole('button', { name: 'Създай курс' }).click();
  const created = await (await response).json();
  await page.getByRole('link', { name: 'Курс #' + created.id, exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Бургас E2E → Прага E2E' })).toBeVisible();
  await page.getByRole('button', { name: 'Редактирай курса' }).click();
  dialog = page.getByRole('dialog');
  await dialog.getByLabel('Начална точка').fill('Варна E2E');
  await dialog.getByRole('button', { name: 'Запази промените' }).click();
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Варна E2E → Прага E2E' })).toBeVisible();
  expect((await (await request.get(`/api/trips/${created.id}`)).json()).origin).toBe('Варна E2E');
  await page.getByRole('button', { name: 'Деактивирай', exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Деактивирай курса' }).click();
  await expect(page).toHaveURL(/\/trips$/);
  expect((await request.get(`/api/trips/${created.id}`)).status()).toBe(404);
});

test('crew add, duplicate rejection, inactive employee and confirmed removal', async ({ page, request, fixture }) => {
  const trip = await createTrip(request, fixture.vehicleId);
  await page.goto(`/trips/${trip.id}`);
  const crew = page.getByRole('region', { name: 'Екипаж на курса' });
  const input = crew.getByLabel('Служител (ID)', { exact: false });
  await input.fill(String(fixture.employeeId));
  await crew.getByRole('button', { name: 'Добави към екипажа' }).click();
  await expect(crew.getByRole('button', { name: 'Премахни служител #' + fixture.employeeId })).toBeVisible();
  await input.fill(String(fixture.employeeId));
  await crew.getByRole('button', { name: 'Добави към екипажа' }).click();
  await expect(crew.getByText('Служителят вече е назначен към курса.')).toBeVisible();
  await input.fill(String(fixture.inactiveEmployeeId));
  await crew.getByRole('button', { name: 'Добави към екипажа' }).click();
  await expect(crew.getByRole('alert')).toContainText('активният служител не е намерен');
  await crew.getByRole('button', { name: 'Премахни служител #' + fixture.employeeId }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Премахни от курса' }).click();
  await expect(crew.getByText('Няма назначени служители.')).toBeVisible();
  await page.reload();
  await expect(page.getByText('Няма назначен екипаж', { exact: true })).toBeVisible();
});

test('stale trip editing recovers by loading the current version', async ({ page, request, fixture }) => {
  const trip = await createTrip(request, fixture.vehicleId);
  await page.goto(`/trips/${trip.id}`);
  await page.getByRole('button', { name: 'Редактирай курса' }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog.getByLabel('Начална точка')).toHaveValue(trip.origin);
  expect((await request.put(`/api/trips/${trip.id}`, { data: tripBody(fixture.vehicleId, {
    origin: 'Променен отвън', expectedVersion: trip.version,
  }) })).status()).toBe(200);
  await dialog.getByLabel('Начална точка').fill('Стара редакция');
  await dialog.getByRole('button', { name: 'Запази промените' }).click();
  await expect(dialog.getByRole('alert')).toContainText('Конфликт');
  await expect(dialog.getByRole('button', { name: 'Запази промените' })).toBeDisabled();
  await dialog.getByRole('button', { name: 'Зареди актуалните данни' }).click();
  await expect(dialog.getByLabel('Начална точка')).toHaveValue('Променен отвън');
  await dialog.getByLabel('Начална точка').fill('Актуална редакция');
  await dialog.getByRole('button', { name: 'Запази промените' }).click();
  await expect(page.getByRole('heading', { name: 'Актуална редакция → Виена E2E' })).toBeVisible();
});

test('shipment form creates a persisted shipment, history and loaded QR image', async ({ page, request, fixture }) => {
  await page.goto('/shipments/new');
  await page.getByLabel('Клиент', { exact: false }).selectOption(String(fixture.customer.id));
  await page.getByLabel('Име на получателя', { exact: false }).fill('Мария Браузър');
  await page.getByLabel('Адрес за доставка', { exact: false }).fill('Виена, Браузър 1');
  await page.getByLabel('Тегло', { exact: false }).fill('12.50');
  await page.getByLabel('Очаквана доставка', { exact: false }).fill('2030-01-01T12:00');
  const response = page.waitForResponse((r) => r.url().endsWith('/api/shipments') && r.request().method() === 'POST');
  await page.getByRole('button', { name: /Създай пратка/ }).click();
  const shipment = await (await response).json();
  await expect(page.getByRole('status')).toContainText(shipment.trackingNumber);
  await page.getByRole('link', { name: 'Детайли' }).click();
  await expect(page.getByRole('heading', { name: 'Пратка #' + shipment.id, exact: true })).toBeVisible();
  await expect(page.getByText('Мария Браузър', { exact: true })).toBeVisible();
  const qr = page.getByRole('img', { name: 'QR код за пратка ' + shipment.trackingNumber });
  await expect(qr).toBeVisible();
  await expect.poll(() => qr.evaluate((image) => image.complete && image.naturalWidth > 0)).toBeTruthy();
  await page.reload();
  await expect(page.getByText('Виена, Браузър 1', { exact: true })).toBeVisible();
  expect((await (await request.get(`/api/shipments/${shipment.id}/history`)).json())).toHaveLength(1);
});

test('shipment assignment persists after a browser reload', async ({ page, request, fixture }) => {
  await page.goto(`/shipments/${fixture.shipment.id}`);
  await page.getByLabel('Курс', { exact: true }).selectOption(String(fixture.trip.id));
  await page.getByRole('button', { name: 'Разпредели', exact: true }).click();
  await expect(page.getByText('Пратката е разпределена към курса.', { exact: true })).toBeVisible();
  await page.reload();
  await expect(page.getByText('Пратката е към курс #' + fixture.trip.id + '.', { exact: true })).toBeVisible();
  expect((await (await request.get(`/api/shipments/${fixture.shipment.id}`)).json()).tripId).toBe(fixture.trip.id);
});

test('capacity conflicts display accurate business/version recovery guidance', async ({ page, request, fixture }) => {
  const heavy = await createShipment(request, fixture.customer.id, 95);
  await page.goto(`/shipments/${heavy.id}`);
  await page.getByLabel('Курс', { exact: true }).selectOption(String(fixture.trip.id));
  await page.getByRole('button', { name: 'Разпредели', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText(/капацитет|тегло/);
  await expect(page.getByRole('alert')).not.toContainText('пратката е променена след зареждането');
  expect(await (await request.get(`/api/shipments/${heavy.id}`)).json()).toMatchObject({ tripId: null, version: 0 });
});

test('stale shipment assignment offers reload and shows persisted data', async ({ page, request, fixture }) => {
  await page.goto(`/shipments/${fixture.shipment.id}`);
  await page.getByLabel('Курс', { exact: true }).selectOption(String(fixture.trip.id));
  expect((await request.put(`/api/shipments/${fixture.shipment.id}/trip`, { data: {
    tripId: fixture.trip.id, expectedVersion: 0,
  } })).status()).toBe(200);
  await page.getByRole('button', { name: 'Разпредели', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('Конфликт');
  await page.getByRole('button', { name: 'Презареди', exact: true }).click();
  await expect(page.getByText('Пратката е към курс #' + fixture.trip.id + '.', { exact: true })).toBeVisible();
});

test('missing and malformed detail routes display recoverable errors', async ({ page }) => {
  for (const id of ['999999999', 'invalid']) {
    await page.goto('/shipments/' + id);
    await expect(page.getByRole('alert')).toContainText('Пратката не е налична');
    await expect(page.getByRole('main')).toHaveCount(1);
  }
  await page.goto('/trips/999999999');
  await expect(page.getByRole('alert')).toContainText('Курсът не е намерен');
});

test('dashboard loads live overdue records and pages through them', async ({ page, request }) => {
  await request.post('/__e2e/overdue');
  await page.goto('/dashboard');
  await expect(page.locator('.dashboardTable tbody tr')).toHaveCount(10);
  const first = await page.locator('.dashboardTable tbody tr').first().textContent();
  await page.getByRole('button', { name: 'Напред →', exact: true }).click();
  await expect(page.getByText('Страница 2', { exact: true })).toBeVisible();
  await expect(page.locator('.dashboardTable tbody tr').first()).not.toHaveText(first);
  await page.getByRole('button', { name: '← Назад', exact: true }).click();
  await expect(page.locator('.dashboardTable tbody tr').first()).toHaveText(first);
});

test('responsive pages preserve one shell without document-level horizontal overflow', async ({ page, fixture }) => {
  for (const route of ['/customers', '/trips', '/vehicles', '/employees', '/shipments/new', `/shipments/${fixture.shipment.id}`, '/dashboard']) {
    await page.goto(route);
    await expect(page.getByRole('main')).toHaveCount(1);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    if (['/customers', '/trips', '/vehicles', '/employees'].includes(route)) await expect(page.getByRole('table')).toBeVisible();
    const width = await page.evaluate(() => ({ page: document.documentElement.scrollWidth, viewport: innerWidth }));
    expect(width.page, route).toBeLessThanOrEqual(width.viewport + 1);
  }
});

test('fleet form creates, rejects duplicates, edits and deactivates a persisted vehicle', async ({ page, request }) => {
  const plate = 'REG-' + unique().toUpperCase();
  await page.goto('/vehicles');
  await page.getByRole('button', { name: 'Нов автомобил', exact: true }).click();
  let dialog = page.getByRole('dialog');
  await dialog.getByLabel('Регистрационен номер', { exact: false }).fill(plate.toLowerCase());
  await dialog.getByLabel('Капацитет (kg)', { exact: false }).fill('100.50');
  await dialog.getByLabel('Марка', { exact: true }).fill('Ford');
  await dialog.getByLabel('Модел', { exact: true }).fill('Transit');
  const response = page.waitForResponse((r) => r.url().endsWith('/api/vehicles') && r.request().method() === 'POST');
  await dialog.getByRole('button', { name: 'Създай автомобил' }).click();
  const vehicle = await (await response).json();
  await expect(page.getByRole('row').filter({ hasText: plate })).toBeVisible();
  await page.getByRole('button', { name: 'Нов автомобил', exact: true }).click();
  dialog = page.getByRole('dialog');
  await dialog.getByLabel('Регистрационен номер', { exact: false }).fill(plate);
  await dialog.getByLabel('Капацитет (kg)', { exact: false }).fill('100');
  await dialog.getByRole('button', { name: 'Създай автомобил' }).click();
  await expect(dialog.getByRole('alert')).toContainText('Регистрационният номер вече се използва');
  await dialog.getByRole('button', { name: 'Отказ', exact: true }).click();
  await page.getByRole('button', { name: 'Редактирай автомобил #' + vehicle.id, exact: true }).click();
  dialog = page.getByRole('dialog');
  await expect(dialog.getByLabel('Капацитет (kg)', { exact: false })).toHaveValue('100.5');
  await dialog.getByLabel('Капацитет (kg)', { exact: false }).fill('120.50');
  await dialog.getByRole('button', { name: 'Запази промените' }).click();
  await expect(dialog).toHaveCount(0);
  await page.reload();
  expect((await (await request.get(`/api/vehicles/${vehicle.id}`)).json()).capacityKg).toBe(120.5);
  await page.getByRole('button', { name: 'Деактивирай автомобил #' + vehicle.id, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Отказ', exact: true }).click();
  await expect(page.getByRole('row').filter({ hasText: plate })).toBeVisible();
  await page.getByRole('button', { name: 'Деактивирай автомобил #' + vehicle.id, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Потвърди деактивацията' }).click();
  await expect(page.getByRole('row').filter({ hasText: plate })).toHaveCount(0);
  expect((await request.get(`/api/vehicles/${vehicle.id}`)).status()).toBe(404);
});

test('employee form creates, edits, handles duplicate number and deactivates', async ({ page, request }) => {
  const number = 'EMP-' + unique().toUpperCase();
  await page.goto('/employees');
  await page.getByRole('button', { name: 'Нов служител', exact: true }).click();
  let dialog = page.getByRole('dialog');
  await dialog.locator('[name=firstName]').fill('Елена');
  await dialog.getByLabel('Фамилия', { exact: false }).fill('Регистър');
  await dialog.getByLabel('Служебен номер', { exact: false }).fill(number.toLowerCase());
  const response = page.waitForResponse((r) => r.url().endsWith('/api/employees') && r.request().method() === 'POST');
  await dialog.getByRole('button', { name: 'Създай служител' }).click();
  const employee = await (await response).json();
  await expect(page.getByRole('row').filter({ hasText: number })).toBeVisible();
  await page.getByRole('button', { name: 'Нов служител', exact: true }).click();
  dialog = page.getByRole('dialog');
  await dialog.locator('[name=firstName]').fill('Дублиран');
  await dialog.getByLabel('Фамилия', { exact: false }).fill('Регистър');
  await dialog.getByLabel('Служебен номер', { exact: false }).fill(number);
  await dialog.getByRole('button', { name: 'Създай служител' }).click();
  await expect(dialog.getByRole('alert')).toContainText('Служебният номер или имейлът вече се използва');
  await dialog.getByRole('button', { name: 'Отказ', exact: true }).click();
  await page.getByRole('button', { name: 'Редактирай служител #' + employee.id, exact: true }).click();
  dialog = page.getByRole('dialog');
  await expect(dialog.locator('[name=firstName]')).toHaveValue('Елена');
  await dialog.getByLabel('Телефон').fill('+359888987654');
  await dialog.getByRole('button', { name: 'Запази промените' }).click();
  await expect(dialog).toHaveCount(0);
  await page.reload();
  await expect(page.getByRole('row').filter({ hasText: number })).toContainText('+359888987654');
  await page.getByRole('button', { name: 'Деактивирай служител #' + employee.id, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Потвърди деактивацията' }).click();
  await expect(page.getByRole('row').filter({ hasText: number })).toHaveCount(0);
  expect((await request.get(`/api/employees/${employee.id}`)).status()).toBe(404);
});

test('fleet UI rejects capacity reduction and deactivation with undelivered shipments', async ({ page, request, fixture }) => {
  await page.goto('/vehicles');
  await page.getByRole('button', { name: 'Редактирай автомобил #' + fixture.vehicleId, exact: true }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog.getByLabel('Капацитет (kg)', { exact: false })).toHaveValue('100');
  await dialog.getByLabel('Капацитет (kg)', { exact: false }).fill('5');
  await dialog.getByRole('button', { name: 'Запази промените' }).click();
  await expect(dialog.getByRole('alert')).toContainText('резервираното тегло');
  await expect(dialog.getByLabel('Капацитет (kg)', { exact: false })).toHaveValue('5');
  await dialog.getByRole('button', { name: 'Отказ', exact: true }).click();
  await page.getByRole('button', { name: 'Деактивирай автомобил #' + fixture.vehicleId, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Потвърди деактивацията' }).click();
  await expect(page.getByRole('dialog').getByRole('alert')).toContainText('недоставени пратки');
  expect((await (await request.get(`/api/vehicles/${fixture.vehicleId}`)).json()).capacityKg).toBe(100);
});

test('employee registry links to active crews and permits deactivation after crew removal', async ({ page, request, fixture }) => {
  await page.goto('/employees');
  await page.getByRole('button', { name: 'Деактивирай служител #' + fixture.employeeId, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Потвърди деактивацията' }).click();
  await expect(page.getByRole('dialog').getByRole('alert')).toContainText('активните курсове');
  await page.getByRole('dialog').getByRole('button', { name: 'Отказ', exact: true }).click();
  await page.getByRole('link', { name: 'Курс #' + fixture.trip.id, exact: true }).click();
  await page.getByRole('button', { name: 'Премахни служител #' + fixture.employeeId, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Премахни от курса' }).click();
  await expect(page.getByText('Няма назначени служители.', { exact: true })).toBeVisible();
  await page.goto('/employees');
  await page.getByRole('button', { name: 'Деактивирай служител #' + fixture.employeeId, exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Потвърди деактивацията' }).click();
  await expect(page.getByRole('button', { name: 'Деактивирай служител #' + fixture.employeeId, exact: true })).toHaveCount(0);
  expect((await request.get(`/api/employees/${fixture.employeeId}`)).status()).toBe(404);
  const history = await (await request.get(`/api/shipments/${fixture.loadedShipment.id}/history`)).json();
  expect(history[2].employeeId).toBe(fixture.employeeId);
});

test('shipment list shows three new saved shipments and opens their details after reload', async ({ page, request, fixture }) => {
  const shipments = [];
  for (let i = 0; i < 3; i++) shipments.push(await createShipment(request, fixture.customer.id));
  await page.goto('/shipments');
  await expect(page.getByRole('table', { name: 'Списък с пратки' })).toBeVisible();
  for (const shipment of shipments) await expect(page.getByRole('link', { name: shipment.trackingNumber, exact: true })).toBeVisible();
  await page.reload();
  await page.getByRole('link', { name: shipments[2].trackingNumber, exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Пратка #' + shipments[2].id, exact: true })).toBeVisible();
  await page.getByRole('link', { name: 'Към пратки', exact: true }).click();
  await expect(page.getByRole('link', { name: shipments[0].trackingNumber, exact: true })).toBeVisible();
  const width = await page.evaluate(() => ({ page: document.documentElement.scrollWidth, viewport: innerWidth }));
  expect(width.page).toBeLessThanOrEqual(width.viewport + 1);
});

test('shipment list supports tracking/status filters, reset and real pagination', async ({ page, request, fixture }) => {
  const shipments = [];
  for (let i = 0; i < 21; i++) shipments.push(await createShipment(request, fixture.customer.id));
  await page.goto('/shipments');
  await expect(page.getByRole('table').locator('tbody tr')).toHaveCount(20);
  const first = shipments[20].trackingNumber;
  await page.getByRole('button', { name: 'Следваща →', exact: true }).click();
  await expect(page.getByText(/^Страница 2 от/)).toBeVisible();
  await expect(page.getByRole('link', { name: first, exact: true })).toHaveCount(0);
  await page.getByRole('searchbox', { name: 'Tracking номер' }).fill(first.toUpperCase());
  await page.getByRole('combobox', { name: 'Статус', exact: true }).selectOption('CREATED');
  await page.getByRole('button', { name: 'Търси', exact: true }).click();
  await expect(page.getByRole('status')).toHaveText('Намерени пратки: 1');
  await expect(page.getByRole('link', { name: first, exact: true })).toBeVisible();
  await page.getByRole('combobox', { name: 'Статус', exact: true }).selectOption('LOADED');
  await page.getByRole('button', { name: 'Търси', exact: true }).click();
  await expect(page.getByText('Няма пратки по избраните филтри.', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Изчисти', exact: true }).click();
  await expect(page.getByRole('searchbox')).toHaveValue('');
  await expect(page.getByRole('table').locator('tbody tr')).toHaveCount(20);
  await expect(page.getByRole('link', { name: first, exact: true })).toBeVisible();
});

test('OpenAPI Swagger UI renders the definition and executes a live read request', async ({ page }) => {
  await page.goto(`http://127.0.0.1:${process.env.E2E_BACKEND_PORT || '18080'}/swagger-ui/index.html`);
  await expect(page.locator('.swagger-ui .info .title')).toContainText('Smart Shipment Tracking API');
  const listing = page.locator('.opblock-get').filter({ has: page.locator('[data-path="/api/shipments"]') });
  await listing.locator('.opblock-summary').click();
  await listing.getByRole('button', { name: 'Try it out', exact: true }).click();
  await listing.getByRole('button', { name: 'Execute', exact: true }).click();
  await expect(listing.locator('.live-responses-table')).toContainText('200');
  await expect(listing.locator('.live-responses-table')).toContainText('totalElements');
});
