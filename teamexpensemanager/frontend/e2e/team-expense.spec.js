import { test, expect } from '@playwright/test';

test.describe('Team Expense Manager E2E', () => {
  test('registers isolated workspace, creates event & expense, checks Settings, and signs out all devices', async ({ page }) => {
    const errors = [];
    page.on('pageerror', (err) => errors.push(err.message));

    const suffix = Date.now();
    const workspaceName = `E2E Studio ${suffix}`;
    const userEmail = `e2e_${suffix}@studio.io`;

    await page.goto('/#/login');
    await expect(page.getByRole('heading', { name: 'Welcome back' })).toBeVisible();

    // Switch to Register New User
    await page.getByRole('button', { name: 'Register New User' }).click();
    await page.getByPlaceholder('e.g. Sarah Connor').fill('E2E Founder');
    await page.getByPlaceholder('name@company.com').fill(userEmail);
    await page.getByPlaceholder('Enter your password').fill('password123');
    await page.getByPlaceholder('e.g. Acme Engineering or Goa Squad').fill(workspaceName);
    await page.getByRole('button', { name: /Register & Sign In/i }).click();

    // Lands on Dashboard with both JWT & Refresh Token stored
    await expect(page).toHaveURL(/#\/$/);
    await expect(page.getByText('Dashboard', { exact: false }).first()).toBeVisible();

    const tokens = await page.evaluate(() => ({
      access: localStorage.getItem('auth_token'),
      refresh: localStorage.getItem('auth_refresh_token'),
    }));
    expect(tokens.access).toBeTruthy();
    expect(tokens.refresh).toBeTruthy();

    // Create a new event inside the new isolated workspace
    await page.goto('/#/events');
    await page.getByRole('button', { name: /Create New Event/i }).click();
    await page.getByPlaceholder('e.g. Goa Trip / Q4 Sprint Offsite').fill(`Offsite ${suffix}`);
    await page.getByPlaceholder('e.g. Hyderabad / Goa').fill('Bengaluru');
    await page.getByPlaceholder('e.g. 50000').fill('25000');
    await page.locator('.modal-footer').getByRole('button', { name: 'Create Event', exact: true }).click();

    await expect(page.getByRole('heading', { name: `Offsite ${suffix}` })).toBeVisible();

    // Open Event Details & Record an Expense
    await page.getByRole('link', { name: /Open Workspace/i }).first().click();
    await expect(page).toHaveURL(/#\/events\/\d+/);

    await page.locator('main').getByRole('button', { name: /Record Expense/i }).first().click();
    await page.getByPlaceholder('e.g., Team Lunch, Flight Tickets').fill('Cloud Workshop');
    await page.getByPlaceholder('0.00').fill('1500');
    const paidBySelect = page.locator('select').filter({ hasText: '-- Who paid? --' });
    await paidBySelect.selectOption({ index: 1 });
    await page.locator('.modal-footer').getByRole('button', { name: /Record Expense/i }).click();

    await expect(page.getByText('Cloud Workshop', { exact: true })).toBeVisible();

    // Verify Audit Trail tab shows the recorded actions
    await page.getByRole('button', { name: /Audit Trail/i }).click();
    await expect(page.locator('table, .card').getByText('Cloud Workshop').first()).toBeVisible();

    // Navigate to Settings, verify workspace + health, then Sign Out All Devices
    await page.goto('/#/settings');
    await expect(page.getByText('Connected', { exact: true })).toBeVisible();
    await expect(page.locator('input.form-control').first()).toHaveValue(workspaceName);

    await page.getByRole('button', { name: /Sign Out All Devices/i }).click();
    await expect(page).toHaveURL(/#\/login/);

    const clearedToken = await page.evaluate(() => localStorage.getItem('auth_token'));
    expect(clearedToken).toBeNull();
    expect(errors).toEqual([]);
  });

  test('seeded admin logs in and Actuator health endpoint responds UP', async ({ page, request }) => {
    const healthRes = await request.get('/actuator/health');
    expect(healthRes.ok()).toBeTruthy();
    const healthBody = await healthRes.json();
    expect(healthBody.status).toBe('UP');

    await page.goto('/#/login');
    await page.getByRole('button', { name: /Sign In to Dashboard/i }).click();

    await expect(page).toHaveURL(/#\/$/);
    await expect(page.getByText(/Total Team Spend|Expenses/i).first()).toBeVisible();
  });
});
