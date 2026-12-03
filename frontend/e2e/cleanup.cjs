const { mkdirSync, writeFileSync } = require('node:fs');
const { createAdminRequest } = require('./auth.cjs');

module.exports = async () => {
  const context = await createAdminRequest(`http://127.0.0.1:${process.env.E2E_BACKEND_PORT || '18080'}`);
  try {
    const response = await context.get('/__e2e/health');
    const environment = await response.json();
    if (!/^e2e_[a-f0-9]{32}$/.test(environment.schema)) throw new Error('Unexpected E2E schema');
    const cleanup = await context.post('/__e2e/cleanup');
    if (!cleanup.ok()) throw new Error('Could not remove E2E schema: ' + cleanup.status());
    mkdirSync('test-results', { recursive: true });
    writeFileSync('test-results/environment.json', JSON.stringify({ ...environment, cleanup: await cleanup.json() }, null, 2));
    console.log('Removed isolated E2E schema: ' + environment.schema);
  } finally { await context.dispose(); }
};
