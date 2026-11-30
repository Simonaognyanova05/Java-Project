const { mkdirSync, writeFileSync } = require('node:fs');

module.exports = async () => {
  const base = `http://127.0.0.1:${process.env.E2E_BACKEND_PORT || '18080'}/__e2e`;
  const response = await fetch(base + '/health');
  const environment = await response.json();
  if (!/^e2e_[a-f0-9]{32}$/.test(environment.schema)) throw new Error('Unexpected E2E schema');
  const cleanup = await fetch(base + '/cleanup', { method: 'POST' });
  if (!cleanup.ok) throw new Error('Could not remove E2E schema: ' + cleanup.status);
  mkdirSync('test-results', { recursive: true });
  writeFileSync('test-results/environment.json', JSON.stringify({ ...environment, cleanup: await cleanup.json() }, null, 2));
  console.log('Removed isolated E2E schema: ' + environment.schema);
};
