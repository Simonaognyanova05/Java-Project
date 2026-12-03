const { request } = require('@playwright/test');

const username = 'e2e-admin';
const password = 'test-admin-password';

async function createAdminRequest(baseURL) {
  const bootstrap = await request.newContext({ baseURL });
  try {
    const session = await bootstrap.get('/api/auth/session');
    if (!session.ok()) throw new Error('Could not initialize admin session: ' + session.status());
    const initial = await bootstrap.storageState();
    const token = initial.cookies.find((cookie) => cookie.name === 'XSRF-TOKEN');
    if (!token) throw new Error('Missing CSRF cookie');
    const login = await bootstrap.post('/api/auth/login', {
      form: { username, password }, headers: { 'X-XSRF-TOKEN': token.value },
    });
    if (login.status() !== 204) throw new Error('Test admin login failed: ' + login.status());
    await bootstrap.get('/api/auth/session');
    const storageState = await bootstrap.storageState();
    const csrf = storageState.cookies.find((cookie) => cookie.name === 'XSRF-TOKEN');
    return await request.newContext({ baseURL, storageState, extraHTTPHeaders: { 'X-XSRF-TOKEN': csrf.value } });
  } finally { await bootstrap.dispose(); }
}

module.exports = { createAdminRequest, username, password };
