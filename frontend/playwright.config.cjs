const { defineConfig, devices } = require('@playwright/test');

module.exports = defineConfig({
  testDir: './e2e',
  globalTeardown: './e2e/cleanup.cjs',
  timeout: 45000,
  expect: { timeout: 10000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list'], ['html', { open: 'never' }], ['json', { outputFile: 'test-results/results.json' }]],
  use: {
    baseURL: 'http://127.0.0.1:13000',
    locale: 'bg-BG',
    timezoneId: 'Europe/Sofia',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'api', testMatch: 'api.spec.cjs' },
    { name: 'chromium', testMatch: 'browser.spec.cjs', use: { ...devices['Desktop Chrome'] } },
    { name: 'firefox', testMatch: 'browser.spec.cjs', use: { ...devices['Desktop Firefox'] } },
    { name: 'webkit', testMatch: 'browser.spec.cjs', use: { ...devices['Desktop Safari'] } },
    { name: 'mobile-chromium', testMatch: 'browser.spec.cjs', use: { ...devices['Pixel 7'] } },
  ],
  webServer: [
    {
      command: 'node e2e/start-backend.cjs',
      url: 'http://127.0.0.1:18080/__e2e/health',
      timeout: 180000,
      reuseExistingServer: false,
      stdout: 'ignore',
      stderr: 'pipe',
    },
    {
      command: 'node e2e/serve-build.cjs',
      url: 'http://127.0.0.1:13000',
      timeout: 30000,
      reuseExistingServer: false,
    },
  ],
});
