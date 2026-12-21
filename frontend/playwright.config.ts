import { defineConfig, devices } from '@playwright/test'

/**
 * Uses the system-installed Chrome via `channel: 'chrome'` so CI does not need
 * to download a browser. Set PLAYWRIGHT_BROWSERS_PATH or fall back to Chromium
 * automatically when Chrome is absent (CI ubuntu runner).
 */
const useChrome = process.env.CI !== 'true'

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? 'github' : 'list',
  timeout: 60_000,
  expect: { timeout: 15_000 },
  use: {
    baseURL: process.env.BASE_URL || 'http://localhost:8080',
    trace: 'retain-on-failure',
    ...(useChrome ? { channel: 'chrome' } : {}),
    ...devices['Desktop Chrome']
  },
  webServer: {
    command: 'cd .. && java -jar target/autobookkeeper-0.1.0.jar --spring.profiles.active=test',
    url: 'http://localhost:8080/api/health',
    reuseExistingServer: !process.env.CI,
    timeout: 120_000
  }
})
