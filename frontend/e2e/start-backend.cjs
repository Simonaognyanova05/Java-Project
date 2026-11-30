const { spawn, spawnSync } = require('node:child_process');
const { readFileSync } = require('node:fs');
const path = require('node:path');

if (process.argv.includes('--backend-tests')) process.env.E2E_DATABASE = 'postgres';

const backend = path.resolve(__dirname, '../../smart-shipment-tracking');
const goals = '-q test-compile dependency:build-classpath -Dmdep.outputFile=target/e2e-classpath.txt';
const build = process.platform === 'win32'
  ? spawnSync('cmd.exe', ['/d', '/s', '/c', `mvnw.cmd ${goals}`], { cwd: backend, stdio: 'inherit' })
  : spawnSync('./mvnw', goals.split(' '), { cwd: backend, stdio: 'inherit' });
if (build.status !== 0) process.exit(build.status || 1);

const classpath = [path.join(backend, 'target/test-classes'), path.join(backend, 'target/classes'),
  readFileSync(path.join(backend, 'target/e2e-classpath.txt'), 'utf8').trim()].join(path.delimiter);
const child = spawn('java', ['-cp', classpath, 'com.smartshipment.e2e.E2eApplication', ...process.argv.slice(2)], {
  cwd: backend, stdio: 'inherit', env: process.env,
});
for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => child.kill(signal));
child.on('exit', (code) => process.exit(code || 0));
child.on('error', (error) => { console.error(error.message); process.exit(1); });
