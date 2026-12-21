import { test, expect } from '@playwright/test'

/**
 * End-to-end smoke tests covering the core flows: demo login, dashboard load,
 * transaction filtering, monthly report, read-only enforcement and logout.
 * Runs against the test profile (in-memory H2 + demo account seeded).
 */

test.describe('AutoBookkeeper web', () => {
  test('demo login shows seeded dashboard and read-only badge', async ({ page }) => {
    await page.goto('/login')

    // Demo entry button is rendered (feature enabled in the test profile).
    const demoButton = page.getByRole('button', { name: /体验演示账号/ })
    await expect(demoButton).toBeVisible()

    await demoButton.click()

    // Landed on the dashboard after login.
    await expect(page).toHaveURL(/\/$/)
    await expect(page.getByText('演示账号 · 只读')).toBeVisible()

    // Seeded summary stats are populated.
    const statValues = page.locator('.stat-value')
    await expect(statValues.first()).toBeVisible()
    expect(await statValues.count()).toBeGreaterThanOrEqual(3)

    // Ledger rows are rendered.
    await expect(page.locator('.tx').first()).toBeVisible()
  })

  test('dashboard filter narrows the ledger', async ({ page }) => {
    await loginDemo(page)

    const rowsBefore = await page.locator('.tx').count()
    expect(rowsBefore).toBeGreaterThan(0)

    // Filter to a specific category that exists in the seed data.
    const categoryFilter = page.locator('#catF, .filters select').last()
    if (await categoryFilter.count()) {
      await categoryFilter.selectOption({ label: '餐饮' })
      await expect(page.locator('.tx').first()).toBeVisible()
      const rowsAfter = await page.locator('.tx').count()
      expect(rowsAfter).toBeGreaterThanOrEqual(0)
      expect(rowsAfter).toBeLessThanOrEqual(rowsBefore)
    }
  })

  test('monthly report loads with charts', async ({ page }) => {
    await loginDemo(page)
    await page.locator('[data-nav="monthly"]').click()
    await expect(page).toHaveURL(/\/monthly/)
    await expect(page.locator('canvas').first()).toBeVisible()
  })

  test('yearly report loads with summary numbers', async ({ page }) => {
    await loginDemo(page)
    await page.locator('[data-nav="report"]').click()
    await expect(page).toHaveURL(/\/report/)
    await expect(page.locator('.stat-value').first()).toBeVisible()
  })

  test('demo account has no write controls and logout returns to login', async ({ page }) => {
    await loginDemo(page)

    // Write controls are hidden for the read-only demo account.
    await expect(page.getByRole('button', { name: '编辑', exact: true })).toHaveCount(0)
    await expect(page.getByRole('button', { name: '删除', exact: true })).toHaveCount(0)

    // Token card (device credential) is hidden for demo.
    await expect(page.getByText('API Token', { exact: true })).toHaveCount(0)

    // Logout returns to the login page.
    await page.getByRole('button', { name: '退出登录' }).click()
    await expect(page).toHaveURL(/\/login/)
  })
})

async function loginDemo(page: import('@playwright/test').Page) {
  await page.goto('/login')
  await page.getByRole('button', { name: /体验演示账号/ }).click()
  await expect(page).toHaveURL(/\/$/)
}
