const { chromium } = require('@playwright/test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { createAdminRequest } = require('../e2e/auth.cjs');

(async () => {
  const output = path.resolve(__dirname, '../uat-results');
  const session = JSON.parse(fs.readFileSync(path.join(output, 'session.json'), 'utf8'));
  assert.equal(session.phase, 'ready', 'Start UAT before running the readiness check');
  const caseCount = JSON.parse(fs.readFileSync(path.join(__dirname, 'scenarios.json'), 'utf8')).length;
  const browser = await chromium.launch();
  let admin;
  try {
    admin = await createAdminRequest(session.baseURL);
    const page = await browser.newPage({ locale: 'bg-BG' });
    await page.context().addCookies((await admin.storageState()).cookies);
    const errors = [];
    page.on('pageerror', (error) => errors.push(error.message));
    await page.goto(pathToFileURL(session.protocol).href);
    await page.getByRole('heading', { name: 'Потребителско приемателно тестване', exact: true }).waitFor();
    assert.equal(await page.locator('article').count(), caseCount);
    assert.equal(await page.locator('article select').evaluateAll((items) => items.every((item) => item.value === 'Неизпълнен')), true);
    assert.equal((await page.locator('article').allTextContents()).some((text) => text.includes('{{')), false);
    const download = page.waitForEvent('download');
    await page.getByRole('button', { name: 'Изтегли резултатите (JSON)' }).click();
    const exported = await download;
    const exportPath = path.join(output, 'protocol-export-smoke.json');
    await exported.saveAs(exportPath);
    const protocol = JSON.parse(fs.readFileSync(exportPath, 'utf8'));
    assert.equal(protocol.decision, 'Не е взето');
    assert.equal(Object.keys(protocol.results).length, caseCount);
    assert.equal(Object.values(protocol.results).every((result) => result.status === 'Неизпълнен'), true);
    await page.reload();
    assert.equal(await page.locator('article select').evaluateAll((items) => items.every((item) => item.value === 'Неизпълнен')), true);
    const health = await (await page.request.get(session.baseURL + '/__e2e/health')).json();
    assert.equal(health.schema, session.schema);
    assert.equal(health.database, session.database);
    const shipment = await (await page.request.get(session.baseURL + '/api/shipments/' + session.tokens.heavyShipmentId)).json();
    assert.equal(shipment.weightKg, 95);
    assert.equal(shipment.tripId, null);
    await page.goto(session.baseURL);
    await page.getByRole('heading', { name: 'Обзор', exact: true }).waitFor();
    await page.locator('.dashboardTable tbody tr').first().waitFor();
    assert.equal(await page.locator('.dashboardTable tbody tr').count(), 10);
    assert.equal(await page.getByRole('main').count(), 1);
    assert.deepEqual(errors, []);
    for (const [route, caption] of [['/vehicles', 'Активни превозни средства'], ['/employees', 'Активни служители']]) {
      await page.goto(session.baseURL + route);
      await page.getByRole('table', { name: caption }).waitFor();
    }
    assert.deepEqual(errors, []);
    await page.screenshot({ path: path.join(output, 'readiness.png'), fullPage: true });
    const result = { checkedAt: new Date().toISOString(), sessionId: session.id, database: health.database,
      environment: 'ready', protocolCases: caseCount, manuallyAccepted: 0, manualDecision: 'Не е взето' };
    fs.writeFileSync(path.join(output, 'readiness.json'), JSON.stringify(result, null, 2));
    console.log(JSON.stringify(result, null, 2));
  } finally { await admin?.dispose(); await browser.close(); }
})().catch((error) => { console.error(error); process.exitCode = 1; });
