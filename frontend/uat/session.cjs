const { spawn, spawnSync, execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const net = require('node:net');
const { randomUUID } = require('node:crypto');
const { createAdminRequest } = require('../e2e/auth.cjs');

const frontend = path.resolve(__dirname, '..');
const backendDirectory = path.resolve(frontend, '../smart-shipment-tracking');
const results = path.join(frontend, 'uat-results');
const stateFile = path.join(results, 'session.json');
const baseURL = 'http://127.0.0.1:13000';
const backendURL = 'http://127.0.0.1:18080';
const delay = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const readState = () => fs.existsSync(stateFile) ? JSON.parse(fs.readFileSync(stateFile, 'utf8')) : null;
const writeState = (state) => {
  const temporary = stateFile + '.' + process.pid + '.tmp';
  fs.writeFileSync(temporary, JSON.stringify(state, null, 2));
  fs.renameSync(temporary, stateFile);
};
let adminRequest;

async function api(route, data) {
  if (adminRequest) {
    const response = await adminRequest.fetch(route, { method: data === undefined ? 'GET' : 'POST', data, timeout: 10000 });
    if (response.ok()) return response.json();
    if (![401, 403].includes(response.status())) throw new Error(route + ': HTTP ' + response.status());
    await adminRequest.dispose();
    adminRequest = null;
  }
  const response = await fetch(backendURL + route, {
    method: data === undefined ? 'GET' : 'POST', signal: AbortSignal.timeout(10000),
    ...(data === undefined ? {} : { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) }),
  });
  if (response.status === 401 || response.status === 403) {
    adminRequest = await createAdminRequest(backendURL);
    return api(route, data);
  }
  if (!response.ok) throw new Error(route + ': HTTP ' + response.status);
  return response.json();
}

async function freePort(port) {
  await new Promise((resolve, reject) => {
    const server = net.createServer();
    server.once('error', () => reject(new Error('Port ' + port + ' is occupied. Stop its server before starting UAT.')));
    server.listen(port, '127.0.0.1', () => server.close(resolve));
  });
}

function killTree(pid) {
  if (!pid) return;
  if (process.platform === 'win32') spawnSync('taskkill', ['/PID', String(pid), '/T', '/F'], { stdio: 'ignore' });
  else { try { process.kill(-pid, 'SIGTERM'); } catch { try { process.kill(pid, 'SIGTERM'); } catch {} } }
}

function printSession(state) {
  console.log(JSON.stringify({ phase: state.phase, url: state.baseURL, database: state.database,
    protocol: state.protocol, id: state.id, tokens: state.tokens }, null, 2));
}

async function start() {
  const previous = readState();
  if (previous?.phase === 'ready') {
    try {
      const health = await api('/__e2e/health');
      if (health.schema === previous.schema) { printSession(previous); return; }
    } catch {}
  }
  await freePort(13000); await freePort(18080);
  const build = process.platform === 'win32'
    ? spawnSync('cmd.exe', ['/d', '/s', '/c', 'npm run build'], { cwd: frontend, stdio: 'inherit', env: { ...process.env, REACT_APP_API_BASE_URL: '/api' } })
    : spawnSync('npm', ['run', 'build'], { cwd: frontend, stdio: 'inherit', env: { ...process.env, REACT_APP_API_BASE_URL: '/api' } });
  if (build.status !== 0) throw new Error('Frontend build failed');
  const goals = '-q test-compile dependency:build-classpath -Dmdep.outputFile=target/e2e-classpath.txt';
  const compiled = process.platform === 'win32'
    ? spawnSync('cmd.exe', ['/d', '/s', '/c', 'mvnw.cmd ' + goals], { cwd: backendDirectory, stdio: 'inherit' })
    : spawnSync('./mvnw', goals.split(' '), { cwd: backendDirectory, stdio: 'inherit' });
  if (compiled.status !== 0) throw new Error('Backend preparation failed');
  fs.mkdirSync(results, { recursive: true });
  const state = { id: new Date().toISOString().slice(0, 10) + '-' + randomUUID().slice(0, 8), phase: 'starting', startedAt: new Date().toISOString() };
  writeState(state);
  const output = fs.openSync(path.join(results, 'session.log'), 'a');
  const child = spawn(process.execPath, [__filename, 'worker'], {
    cwd: frontend, detached: true, stdio: ['ignore', output, output],
    env: { ...process.env, E2E_DATABASE: process.env.UAT_DATABASE || 'postgres' },
  });
  child.unref(); fs.closeSync(output);
  for (let i = 0; i < 180; i++) {
    const current = readState();
    if (current?.phase === 'ready') { printSession(current); return; }
    if (current?.phase === 'failed') throw new Error(current.error + '. See uat-results/session.log');
    await delay(1000);
  }
  const current = readState();
  if (current?.schema) { try { await api('/__e2e/cleanup', {}); } catch {} }
  killTree(child.pid);
  writeState({ ...current, phase: 'failed', error: 'Startup timed out' });
  throw new Error('UAT startup timed out. See uat-results/session.log');
}

async function worker() {
  let state = { ...readState(), pid: process.pid };
  writeState(state);
  const childOptions = { cwd: frontend, stdio: 'inherit', detached: process.platform === 'win32', windowsHide: true };
  const classpath = [path.join(backendDirectory, 'target/test-classes'), path.join(backendDirectory, 'target/classes'),
    fs.readFileSync(path.join(backendDirectory, 'target/e2e-classpath.txt'), 'utf8').trim()].join(path.delimiter);
  const backend = spawn('java', ['-cp', classpath, 'com.smartshipment.e2e.E2eApplication'], { ...childOptions, cwd: backendDirectory });
  const server = spawn(process.execPath, [path.join(frontend, 'e2e/serve-build.cjs')], childOptions);
  backend.on('exit', (code, signal) => console.log('Backend launcher exited:', code, signal));
  server.on('exit', (code, signal) => console.log('Frontend server exited:', code, signal));
  let stopped = false;
  const shutdown = async () => {
    if (stopped) return;
    stopped = true;
    if (state.schema) { try { await api('/__e2e/cleanup', {}); } catch {} }
    killTree(backend.pid); killTree(server.pid);
    process.exit(0);
  };
  process.on('SIGTERM', shutdown); process.on('SIGINT', shutdown);
  try {
    let health;
    for (let i = 0; i < 150; i++) {
      if (backend.exitCode !== null || server.exitCode !== null) {
        throw new Error('A UAT server exited during startup (backend=' + backend.exitCode + ', frontend=' + server.exitCode + ')');
      }
      try { health = await api('/__e2e/health'); break; } catch { await delay(1000); }
    }
    if (!health || !/^e2e_[a-f0-9]{32}$/.test(health.schema)) throw new Error('Isolated test backend did not become ready');
    state = { ...state, schema: health.schema, database: health.database };
    writeState(state);
    const fixture = await api('/__e2e/fixtures', {});
    await api('/__e2e/overdue', {});
    const emptyTrip = await api('/api/trips', { origin: 'Пловдив UAT', destination: 'Берлин UAT',
      departureAt: new Date(Date.now() + 86400000).toISOString(), expectedArrivalAt: new Date(Date.now() + 172800000).toISOString(), vehicleId: fixture.vehicleId });
    const heavy = await api('/api/shipments', { customerId: fixture.customer.id, recipientName: 'Тежка UAT пратка',
      deliveryAddress: 'Виена, Тестова 95', weightKg: 95, expectedDeliveryAt: new Date(Date.now() + 604800000).toISOString() });
    const removable = await api('/api/customers', { firstName: 'За', lastName: 'Изтриване', email: 'remove-' + state.id + '@example.com', phone: '' });
    const tokens = { baseURL, vehicleId: fixture.vehicleId, tripId: fixture.trip.id, emptyTripId: emptyTrip.id,
      employeeId: fixture.employeeId, inactiveEmployeeId: fixture.inactiveEmployeeId,
      seedCustomerEmail: fixture.customer.email, removableCustomerEmail: removable.email,
      newCustomerEmail: 'uat-' + state.id + '@example.com', shipmentId: fixture.shipment.id, heavyShipmentId: heavy.id,
      newVehiclePlate: ('UAT-' + state.id).toUpperCase(), newEmployeeNumber: ('UAT-' + state.id).toUpperCase(),
      newEmployeeEmail: 'staff-' + state.id + '@example.com' };
    const revision = execFileSync('git', ['rev-parse', '--short', 'HEAD'], { cwd: frontend, encoding: 'utf8' }).trim();
    const session = { id: state.id, baseURL, revision, database: health.database, startedAt: state.startedAt, tokens };
    const scenarios = JSON.parse(fs.readFileSync(path.join(__dirname, 'scenarios.json'), 'utf8'));
    const template = fs.readFileSync(path.join(__dirname, 'protocol.html'), 'utf8');
    const html = template.replace('__UAT_PAYLOAD__', JSON.stringify({ session, scenarios }).replace(/</g, '\\u003c'));
    const outputDir = process.env.UAT_OUTPUT_DIR || path.join(os.homedir(), 'Downloads');
    const protocol = path.join(fs.existsSync(outputDir) ? outputDir : results, 'UAT-Smart-Shipment-Tracking-' + state.id + '.html');
    fs.writeFileSync(protocol, html, 'utf8');
    state = { ...state, ...session, phase: 'ready', protocol };
    writeState(state); printSession(state);
  } catch (error) {
    writeState({ ...state, phase: 'failed', error: error.message });
    console.error(error.message);
    await shutdown();
  }
}

async function stop() {
  const state = readState();
  if (!state || state.phase === 'stopped') { console.log('No active UAT session'); return; }
  if (state.schema) {
    const health = await api('/__e2e/health');
    if (health.schema !== state.schema) throw new Error('Backend belongs to a different session; refusing to stop it');
    await api('/__e2e/cleanup', {});
  }
  killTree(state.pid);
  writeState({ ...state, phase: 'stopped', stoppedAt: new Date().toISOString() });
  console.log('UAT stopped; isolated test schema removed. The protocol file is retained.');
}

const action = process.argv[2] || 'status';
const run = action === 'start' ? start : action === 'stop' ? stop : action === 'worker' ? worker
  : action === 'status' ? async () => printSession(readState() || { phase: 'not-started' })
    : async () => { throw new Error('Use start, stop, or status'); };
run().catch((error) => { console.error(error.message); process.exitCode = 1; })
  .finally(async () => { if (action !== 'worker') await adminRequest?.dispose(); });
