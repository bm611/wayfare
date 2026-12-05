import { test, expect } from '@playwright/test';

async function capture(page, options) {
  await page.evaluate(() => document.fonts.ready);
  // Motion springs and CountUp use JS animation, not CSS animations.
  await page.waitForTimeout(1200);
  await page.screenshot(options);
}

const user = { id: 'traveller-you', aud: 'authenticated', role: 'authenticated', email: 'traveller@example.test', user_metadata: {}, app_metadata: {}, created_at: '2026-01-01T00:00:00Z' };
const session = { access_token: `${Buffer.from('{"alg":"HS256"}').toString('base64url')}.${Buffer.from(JSON.stringify({ sub: user.id, exp: 4102444800 })).toString('base64url')}.test`, refresh_token: 'test-refresh', expires_at: 4102444800, expires_in: 3600, token_type: 'bearer', user };
const trip = { id: 'lisbon', user_id: user.id, name: 'A week in Lisbon', destination: 'Lisbon, Portugal', start_date: '2026-09-03', end_date: '2026-09-09', budget: 1500, currency: 'EUR', accent: 'clay', cover_status: 'ready', cover_art: null, created_at: '2026-09-01T00:00:00Z' };
const expenses = [
  { id: 'flight', title: 'Flights to Lisbon', amount: 200, category: 'flights', user_id: user.id, spent_on: '2026-09-01', note: null },
  { id: 'hotel', title: 'Hotel deposit', amount: 50, category: 'stays', user_id: user.id, spent_on: '2026-09-01', note: null },
  { id: 'museum', title: 'Museum tickets', amount: 30, category: 'activities', user_id: user.id, spent_on: '2026-09-04', note: null },
  { id: 'souvenirs', title: 'Souvenirs', amount: 20, category: 'shopping', user_id: user.id, spent_on: '2026-09-04', note: null },
  { id: 'dinner', title: 'Dinner by the river', amount: 50, category: 'food', user_id: user.id, spent_on: '2026-09-05', note: 'Booked a table outside' },
  { id: 'tram', title: 'Tram tickets', amount: 10, category: 'transport', user_id: user.id, spent_on: '2026-09-05', note: null },
].map((expense) => ({ ...expense, trip_id: trip.id, original_currency: null, original_amount: null, fx_rate: null, created_at: '2026-09-05T10:00:00Z' }));

let planSeq = 0;
const planItem = (fields) => ({
  id: `seed-${++planSeq}`, trip_id: trip.id, created_by: user.id, kind: 'activities', title: 'Plan item',
  start_date: null, start_time: null, end_date: null, end_time: null, location: null, confirmation: null,
  details: {}, estimated_cost: null, expense_id: null, note: null,
  created_at: `2026-09-01T00:00:${String(planSeq).padStart(2, '0')}Z`, updated_at: '2026-09-01T00:00:00Z',
  ...fields,
});
const lisbonPlan = [
  { kind: 'flights', title: 'Amsterdam → Lisbon', start_date: '2026-09-02', start_time: '18:20', end_time: '20:05', details: { from: 'AMS', to: 'LIS', flight_number: 'TP 669' } },
  { kind: 'stays', title: 'Hotel Avenida', start_date: '2026-09-03', start_time: '15:00', end_date: '2026-09-06', end_time: '11:00', location: 'Av. da Liberdade 123' },
  { kind: 'food', title: 'Breakfast at Manteigaria', start_date: '2026-09-05', start_time: '09:00' },
  { kind: 'activities', title: 'Gulbenkian Museum', start_date: '2026-09-05', start_time: '14:00', end_time: '16:30', location: 'Av. de Berna 45A' },
  { kind: 'transport', title: 'Train to Porto', start_date: '2026-09-06', start_time: '12:39', end_time: '15:30', details: { mode: 'train', from: 'Santa Apolónia', to: 'Porto Campanhã' } },
  { kind: 'other', title: 'Day trip to Sintra' },
];

async function mockApp(page, options = {}) {
  await page.clock.setFixedTime(new Date('2026-09-05T12:00:00+02:00'));
  if (options.signedIn !== false) await page.addInitScript((value) => localStorage.setItem('sb-wayfare-test-auth-token', JSON.stringify(value)), session);
  const requests = [];
  let rows = expenses.map((e) => ({ ...e }));
  let planRows = (options.plan ?? []).map((item) => planItem(item));
  const currentTrip = { ...trip, ...options.trip };
  await page.route('https://wayfare-test.supabase.co/**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const body = request.postDataJSON();
    requests.push({ path: url.pathname, method: request.method(), body, url: request.url() });
    let data = {};
    if (url.pathname.endsWith('/trip_summaries')) {
      data = [currentTrip,
        { ...trip, id: 'upcoming', name: 'Autumn in Kyoto', start_date: '2026-10-01', end_date: '2026-10-10' },
        { ...trip, id: 'past', name: 'Summer in Rome', start_date: '2026-07-01', end_date: '2026-07-07' },
        { ...trip, id: 'open', name: 'Next adventure', start_date: null, end_date: null },
      ].map((item) => ({
        ...item, spent: item.id === trip.id ? rows.reduce((sum, row) => sum + row.amount, 0) : 0, entries: item.id === trip.id ? rows.length : 0,
        planned_unpaid: item.id === trip.id ? planRows.filter((row) => !row.expense_id).reduce((sum, row) => sum + (row.estimated_cost ?? 0), 0) : 0,
      }));
    } else if (url.pathname.endsWith('/trips')) {
      if (request.method() === 'PATCH') Object.assign(currentTrip, body);
      data = url.searchParams.has('id') ? currentTrip : [currentTrip,
        { ...trip, id: 'upcoming', name: 'Autumn in Kyoto', start_date: '2026-10-01', end_date: '2026-10-10' },
        { ...trip, id: 'past', name: 'Summer in Rome', start_date: '2026-07-01', end_date: '2026-07-07' },
        { ...trip, id: 'open', name: 'Next adventure', start_date: null, end_date: null },
      ];
    } else if (url.pathname.endsWith('/plan_items')) {
      const id = url.searchParams.get('id')?.replace('eq.', '');
      if (request.method() === 'POST') {
        data = planItem({ ...body, id: `plan-${planRows.length + 1}` });
        planRows.push(data);
      } else if (request.method() === 'PATCH') {
        planRows = planRows.map((row) => row.id === id ? { ...row, ...body } : row);
        data = planRows.find((row) => row.id === id);
      } else if (request.method() === 'DELETE') {
        planRows = planRows.filter((row) => row.id !== id);
        data = [];
      } else data = planRows;
    } else if (url.pathname.endsWith('/expenses')) {
      if (request.method() === 'POST') {
        if (options.saveDelay) await new Promise((resolve) => setTimeout(resolve, options.saveDelay));
        data = { ...body, id: `new-${rows.length}`, created_at: '2026-09-05T12:00:00Z' };
        rows.push(data);
      } else if (request.method() === 'PATCH') {
        const id = url.searchParams.get('id').replace('eq.', '');
        rows = rows.map((row) => row.id === id ? { ...row, ...body } : row);
        data = rows.find((row) => row.id === id);
      } else if (request.method() === 'DELETE') {
        const id = url.searchParams.get('id').replace('eq.', '');
        rows = rows.filter((row) => row.id !== id);
        // As the database does: the plan item it paid for becomes unpaid.
        planRows = planRows.map((row) => row.expense_id === id ? { ...row, expense_id: null } : row);
        data = [];
      } else data = rows;
    } else if (url.pathname.endsWith('/profiles')) data = [{ id: user.id, display_name: 'Alex' }];
    else if (url.pathname.endsWith('/user')) data = user;
    else if (url.pathname.endsWith('/token')) data = session;
    else if (url.pathname.endsWith('/signup')) data = { user, session: null };
    if (Array.isArray(data) && request.method() === "GET") {
      const offset = Number(url.searchParams.get("offset") ?? 0);
      data = data.slice(offset, offset + Number(url.searchParams.get("limit") ?? data.length));
    }
    await route.fulfill({ json: data });
  });
  await page.route('**/*frankfurter*/**', (route) => route.abort());
  await page.route('**/.netlify/**', (route) => route.fulfill({ status: 202, body: '' }));
  return requests;
}

test('budget, grouped trips, ledger search and filters', async ({ page }, testInfo) => {
  await mockApp(page);
  await page.goto('/');
  for (const name of ['Active trips', 'Upcoming trips', 'Past trips', 'Dates open']) await expect(page.getByRole('heading', { name, exact: false })).toBeVisible();
  await capture(page, { path: testInfo.outputPath('trips.png'), fullPage: true });
  await page.locator('a[href="/trip/lisbon"]').click();
  await page.getByRole('tab', { name: 'Budget' }).click();
  await expect(page.getByText('Left to spend', { exact: true })).toBeVisible();
  await expect(page.getByText('€228.00')).toBeVisible();
  await expect(page.getByText('Group budget', { exact: false })).toHaveCount(0);
  await page.getByRole('button', { name: 'Trip options' }).click();
  await expect(page.getByRole('menuitem', { name: /sharing/i })).toHaveCount(0);
  await page.keyboard.press('Escape');
  await expect(page.getByRole('meter', { name: 'Budget used' })).toHaveAttribute('aria-valuetext', '24% of budget used');
  await expect(page.getByLabel('Search expenses')).toHaveCount(0);
  await expect(page.getByLabel('Category', { exact: true })).toHaveCount(0);
  await capture(page, { path: testInfo.outputPath('trip-mobile.png'), fullPage: true });
  await page.locator('#ledger').scrollIntoViewIfNeeded();
  await capture(page, { path: testInfo.outputPath('ledger-collapsed.png') });
  await page.getByRole('button', { name: 'Show search' }).click();
  await page.getByLabel('Search expenses').fill('outside');
  await expect(page.getByRole('status')).toHaveText('1 matching expense');
  await expect(page.getByRole('button', { name: /^Dinner by the river/ })).toBeVisible();
  await page.getByRole('button', { name: 'Show filters' }).click();
  await page.getByLabel('Category', { exact: true }).selectOption('transport');
  await expect(page.getByText('No entries match these filters.')).toBeVisible();
  await capture(page, { path: testInfo.outputPath('no-results.png'), fullPage: true });
  await page.getByRole('button', { name: 'Clear filters' }).click();
  await page.getByText('Spending by category', { exact: true }).click();
  await page.getByRole('button', { name: /Food/ }).click();
  await expect(page.getByLabel('Category', { exact: true })).toHaveValue('food');
  await expect(page.getByLabel('Paid by', { exact: true })).toHaveCount(0);
  await expect(page.getByRole('status')).toHaveText('1 matching expense');
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.getByRole('button', { name: 'Clear filters' }).click();
  await page.evaluate(() => window.scrollTo(0, 0));
  await capture(page, { path: testInfo.outputPath('trip-desktop.png'), fullPage: true });
});

test('fast entry, currency preference, focus, discard and busy protection', async ({ page }, testInfo) => {
  const requests = await mockApp(page, { saveDelay: 700 });
  await page.goto('/trip/lisbon?view=budget');
  const add = page.getByRole('button', { name: 'Add expense', exact: true }).filter({ visible: true });
  await add.click();
  const dialog = page.getByRole('dialog');
  await expect(page.getByLabel('Amount', { exact: true })).toBeFocused();
  await expect(page.getByLabel('Note', { exact: true })).toHaveCount(0);
  await expect(page.locator('main > header')).toHaveAttribute('inert', '');
  await page.getByRole('button', { name: 'Close', exact: true }).focus();
  await page.keyboard.press('Shift+Tab');
  await expect(page.getByRole('button', { name: 'Add to the ledger' })).toBeFocused();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('button', { name: 'Close', exact: true })).toBeFocused();
  await page.getByLabel('Amount', { exact: true }).fill('12');
  await page.getByLabel('For', { exact: true }).fill('Airport coffee');
  await page.getByLabel('Paid in').selectOption('USD');
  await page.keyboard.press('Escape');
  await expect(page.getByText('Discard your changes?')).toBeVisible();
  await capture(page, { path: testInfo.outputPath('discard.png') });
  await page.getByRole('button', { name: 'Keep editing' }).click();
  await expect(page.getByLabel('Amount', { exact: true })).toHaveValue('12');
  await page.getByRole('button', { name: /More details/ }).click();
  await page.getByLabel('Note', { exact: true }).fill('Before boarding');
  await page.getByLabel('Note', { exact: true }).scrollIntoViewIfNeeded();
  const noteBox = await page.getByLabel('Note', { exact: true }).boundingBox();
  const saveBox = await page.getByRole('button', { name: 'Add to the ledger' }).boundingBox();
  expect(noteBox.y + noteBox.height).toBeLessThanOrEqual(saveBox.y);
  await capture(page, { path: testInfo.outputPath('expense.png') });
  await page.getByRole('button', { name: 'Add to the ledger' }).click();
  await page.keyboard.press('Escape');
  await expect(dialog).toBeVisible();
  await expect(dialog).toHaveCount(0);
  await expect(add).toBeFocused();
  expect(requests.filter((r) => r.path.endsWith('/expenses') && r.method === 'POST')).toHaveLength(1);
  await add.click();
  await expect(page.getByLabel('Paid in')).toHaveValue('USD');
  await page.getByLabel('Amount', { exact: true }).fill('5');
  await page.getByRole('button', { name: 'Close', exact: true }).click();
  await page.getByRole('button', { name: 'Discard', exact: true }).click();
  await expect(dialog).toHaveCount(0);
  await add.click();
  await expect(page.getByLabel('Amount', { exact: true })).toHaveValue('');
  await page.setViewportSize({ width: 390, height: 460 });
  await expect(page.getByRole('button', { name: 'Add to the ledger' })).toBeInViewport();
  await capture(page, { path: testInfo.outputPath('short-viewport.png') });
  const scrollArea = dialog.locator('.overflow-y-auto');
  const contentBox = await scrollArea.boundingBox();
  const footerBox = await dialog.locator('footer').boundingBox();
  expect(contentBox.y + contentBox.height).toBeLessThanOrEqual(footerBox.y + 1);
  await page.getByRole('button', { name: /More details/ }).scrollIntoViewIfNeeded();
  await expect(page.getByRole('button', { name: /More details/ })).toBeInViewport();
  await expect(page.getByRole('button', { name: 'Add to the ledger' })).toBeInViewport();
  await capture(page, { path: testInfo.outputPath('short-scrolled.png') });
});

test('every entry opens for editing and there is no way to join a trip', async ({ page }) => {
  await mockApp(page);
  await page.goto('/');
  await expect(page.getByRole('button', { name: 'Join a trip' })).toHaveCount(0);
  await page.goto('/join/BCDF2345');
  await expect(page).toHaveURL('http://127.0.0.1:5187/');
  await page.goto('/trip/lisbon?view=budget');
  await page.getByRole('button', { name: /^Dinner by the river/ }).click();
  await expect(page.getByRole('button', { name: 'Save changes' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Delete entry' })).toBeVisible();
});

test('trip drafts are protected and narrow layouts do not overflow', async ({ page }, testInfo) => {
  await mockApp(page);
  await page.setViewportSize({ width: 320, height: 740 });
  await page.goto('/');
  await page.getByRole('button', { name: 'New trip' }).click();
  await expect(page.getByLabel('Trip name')).toBeFocused();
  await page.getByLabel('Trip name').fill('Weekend away');
  await page.keyboard.press('Escape');
  await expect(page.getByText('Discard your changes?')).toBeVisible();
  await page.getByRole('button', { name: 'Discard', exact: true }).click();
  await expect(page.getByRole('dialog')).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'New trip' })).toBeFocused();
  await page.getByRole('button', { name: 'New trip' }).click();
  await expect(page.getByLabel('Trip name')).toHaveValue('');
  await capture(page, { path: testInfo.outputPath('trip-sheet.png') });
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
});

test('over-budget, zero-budget and last-day guidance', async ({ page }, testInfo) => {
  await mockApp(page, { trip: { budget: 300, end_date: '2026-09-05' } });
  await page.goto('/trip/lisbon?view=budget');
  // Over budget, the shortfall is the headline and there is no per-day allowance left to offer.
  await expect(page.getByText('Over budget', { exact: true })).toBeVisible();
  await expect(page.getByText('€60.00', { exact: true })).toBeVisible();
  await expect(page.getByText('available per day', { exact: false })).toHaveCount(0);
  await expect(page.getByRole('meter', { name: 'Budget used' })).toHaveAttribute('aria-valuetext', '120% of budget used');
  await capture(page, { path: testInfo.outputPath('over-budget.png'), fullPage: true });
  await page.getByRole('button', { name: 'Trip options' }).click();
  await page.getByRole('menuitem', { name: 'Edit trip' }).click();
  await page.getByRole('dialog').getByLabel('Budget', { exact: true }).fill('0');
  await page.getByRole('button', { name: 'Save changes' }).click();
  await expect(page.getByRole('button', { name: 'Set a budget' })).toBeVisible();
  await expect(page.getByText('available per day', { exact: false })).toHaveCount(0);
  await expect(page.getByRole('meter', { name: 'Budget used' })).toHaveCount(0);
});

test('password visibility and reset request with cooldown', async ({ page }, testInfo) => {
  const requests = await mockApp(page, { signedIn: false });
  await page.goto('/auth');
  await page.getByRole('button', { name: 'Show password' }).click();
  await expect(page.getByLabel('Password', { exact: true })).toHaveAttribute('type', 'text');
  await page.getByRole('button', { name: 'Hide password' }).click();
  await expect(page.getByLabel('Password', { exact: true })).toHaveAttribute('type', 'password');
  await page.getByRole('button', { name: 'Forgot password?' }).click();
  await page.getByLabel('Email').fill(user.email);
  await page.getByRole('button', { name: 'Send reset link' }).click();
  await expect(page.getByRole('status')).toContainText('If an account exists');
  await expect(page.getByRole('button', { name: /Send again in/ })).toBeDisabled();
  const request = requests.find((r) => r.path.endsWith('/recover'));
  expect(new URL(request.url).searchParams.get('redirect_to')).toBe('http://127.0.0.1:5187/auth?mode=recovery');
  await capture(page, { path: testInfo.outputPath('reset-request.png'), fullPage: true });
});

test('recovery session survives reload and completes password update', async ({ page }, testInfo) => {
  const requests = await mockApp(page);
  await page.goto('/auth?mode=recovery');
  await page.reload();
  await expect(page.getByLabel('New password', { exact: true })).toBeVisible();
  await capture(page, { path: testInfo.outputPath('new-password.png'), fullPage: true });
  await page.getByLabel('New password', { exact: true }).fill('new-test-password');
  await page.getByRole('button', { name: 'Update password' }).click();
  await expect(page).toHaveURL('http://127.0.0.1:5187/');
  expect(requests.some((r) => r.path.endsWith('/user') && r.method === 'PUT' && r.body.password === 'new-test-password')).toBe(true);
});

test('expired recovery links offer a fresh reset', async ({ page }, testInfo) => {
  await mockApp(page, { signedIn: false });
  await page.goto('/auth?mode=recovery#error=access_denied&error_description=expired');
  await expect(page.getByText('This reset link is invalid', { exact: false })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Update password' })).toBeDisabled();
  await capture(page, { path: testInfo.outputPath('expired-link.png'), fullPage: true });
  await page.getByRole('button', { name: 'Request a new link' }).click();
  await expect(page.getByRole('button', { name: 'Send reset link' })).toBeVisible();
});

test('confirmation resend is throttled and reports success', async ({ page }, testInfo) => {
  await page.clock.install();
  const requests = await mockApp(page, { signedIn: false });
  await page.goto('/auth');
  await page.getByRole('button', { name: 'Create an account' }).click();
  await page.getByLabel('Email').fill(user.email);
  await page.getByLabel('Password', { exact: true }).fill('test-password');
  await page.getByRole('button', { name: 'Create account', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Check your inbox' })).toBeVisible();
  await expect(page.getByRole('button', { name: /Resend in/ })).toBeDisabled();
  // Let React commit each tick before advancing the next scheduled timeout.
  for (let remaining = 59; remaining >= 0; remaining--) {
    await page.clock.runFor(1000);
    const name = remaining ? `Resend in ${remaining}s` : 'Resend confirmation email';
    await expect(page.getByRole('button', { name, exact: true })).toBeVisible();
  }
  await expect(page.getByRole('button', { name: 'Resend confirmation email' })).toBeEnabled();
  await page.getByRole('button', { name: 'Resend confirmation email' }).click();
  await expect(page.getByRole('status')).toHaveText('Confirmation email resent.');
  expect(requests.some((r) => r.path.endsWith('/resend') && r.body.type === 'signup')).toBe(true);
  await capture(page, { path: testInfo.outputPath('confirmation.png'), fullPage: true });
});

test('trip summaries avoid downloading the expense ledger', async ({ page }) => {
  const requests = await mockApp(page);
  await page.goto('/');
  await expect(page.locator('a[href="/trip/lisbon"]')).toContainText('€360');
  expect(requests.some((request) => request.path.endsWith('/trip_summaries'))).toBe(true);
  expect(requests.some((request) => request.path.endsWith('/expenses'))).toBe(false);
});

test('trip cards carry the passport stamp drawn for them', async ({ page }, testInfo) => {
  const art = { v: 1, label: 'LISBOA', fallback: false, paths: ['M4 52 L60 52', 'M10 52 L10 30 L20 30 L20 52'] };
  await mockApp(page, { trip: { cover_art: art } });
  await page.goto('/');
  const card = page.locator('a[href="/trip/lisbon"]');
  await expect(card.locator('.stamp-mark path')).toHaveCount(2);
  await expect(card.locator('.stamp')).toContainText('LISBOA');
  await expect(card.locator('.stamp')).toContainText('SEP 2026');
  await expect(card).toContainText('A week in Lisbon');
  await capture(page, { path: testInfo.outputPath('stamp-card.png'), fullPage: true });
});

test('leaving the trips page cancels an in-flight cover poll', async ({ page }) => {
  await mockApp(page, { trip: { cover_status: 'pending' } });
  await page.clock.install();
  let polls = 0;
  let release;
  const held = new Promise((resolve) => { release = resolve; });
  await page.route('**/rest/v1/trips?*', async (route) => {
    if (!new URL(route.request().url()).searchParams.get('select')?.includes('cover_art,')) return route.fallback();
    polls++;
    await held;
    await route.fulfill({ json: [{ id: trip.id, cover_art: null, cover_status: 'pending' }] });
  });
  await page.goto('/');
  await expect(page.locator('a[href="/trip/lisbon"]')).toBeVisible();
  await page.clock.fastForward(4000);
  await expect.poll(() => polls).toBe(1);
  await page.locator('a[href="/trip/lisbon"]').click();
  await expect(page.getByRole('heading', { name: trip.destination })).toBeVisible();
  release();
  await page.clock.fastForward(16000);
  expect(polls).toBe(1);
});

test('switching trips ignores a late response from the previous ledger', async ({ page }) => {
  await mockApp(page);
  let release;
  let started = false;
  const held = new Promise((resolve) => { release = resolve; });
  await page.route('**/rest/v1/expenses?*', async (route) => {
    const url = new URL(route.request().url());
    if (url.searchParams.get('trip_id') !== 'eq.lisbon') return route.fallback();
    started = true;
    await held;
    await route.fulfill({ json: [] });
  });
  await page.goto('/trip/lisbon?view=budget');
  await expect.poll(() => started).toBe(true);
  await page.evaluate(() => {
    window.history.pushState({}, '', '/trip/kyoto?view=budget');
    window.dispatchEvent(new PopStateEvent('popstate'));
  });
  await expect(page.getByRole('button', { name: /^Dinner by the river/ })).toBeVisible();
  release();
  await expect(page.getByRole('button', { name: /^Dinner by the river/ })).toBeVisible();
  await expect(page.getByRole('meter', { name: 'Budget used' })).toHaveAttribute('aria-valuetext', '24% of budget used');
});

test('the plan lays the trip out day by day and opens on today', async ({ page }, testInfo) => {
  await mockApp(page, { plan: lisbonPlan });
  await page.goto('/trip/lisbon');
  await expect(page.getByRole('tab', { name: 'Plan' })).toHaveAttribute('aria-selected', 'true');
  await expect(page.getByRole('region', { name: /^Day \d/ })).toHaveCount(7);

  const today = page.getByRole('region', { name: 'Day 3, Sat, Sep 5' });
  await expect(today).toContainText('Today');
  await expect(today).toBeInViewport();
  const rows = today.getByRole('button', { name: /^(?!Add to)/ });
  await expect(rows).toHaveText([
    /^Breakfast at Manteigaria09:00$/,
    /^Gulbenkian Museum14:00 – 16:30 · Av\. de Berna 45ANext$/,
    /^Hotel AvenidaNight 3 of 3$/,
  ]);

  await expect(page.getByRole('region', { name: 'Day 1, Thu, Sep 3' })).toContainText('Check-in · 15:00 · 3 nights · Av. da Liberdade 123');
  await expect(page.getByRole('region', { name: 'Day 4, Sun, Sep 6' })).toContainText('Check-out · 11:00');
  await expect(page.getByRole('region', { name: 'Day 4, Sun, Sep 6' })).toContainText('12:39 – 15:30 · Santa Apolónia → Porto Campanhã');
  await expect(page.getByRole('region', { name: 'Day 7, Wed, Sep 9' })).toContainText('Nothing planned');

  const before = page.locator('section').filter({ has: page.getByRole('heading', { name: 'Before the trip' }) });
  await expect(before).toContainText('Amsterdam → Lisbon');
  await expect(before).toContainText('18:20 – 20:05 · AMS → LIS');
  const later = page.locator('section').filter({ has: page.getByRole('heading', { name: 'Not scheduled yet' }) });
  await expect(later).toContainText('Day trip to Sintra');

  await capture(page, { path: testInfo.outputPath('plan-today.png') });
  await page.evaluate(() => window.scrollTo(0, 0));
  await capture(page, { path: testInfo.outputPath('plan.png'), fullPage: true });
});

test('adding, validating, editing and removing plan items', async ({ page }, testInfo) => {
  const requests = await mockApp(page, { plan: lisbonPlan });
  await page.goto('/trip/lisbon');
  const dialog = page.getByRole('dialog');

  // From a day's header: the date is already filled in.
  await page.getByRole('button', { name: 'Add to Mon, Sep 7' }).click();
  await expect(dialog.getByLabel('What', { exact: true })).toBeFocused();
  await dialog.getByRole('button', { name: 'Stays' }).click();
  await expect(dialog.getByLabel('Check-in date')).toHaveValue('2026-09-07');
  await dialog.getByLabel("Where you're staying").fill('Casa do Porto');
  await dialog.getByLabel('Check-in time').fill('15:00');
  await dialog.getByLabel('Check-out date').fill('2026-09-09');
  await dialog.getByLabel('Check-out time').fill('10:00');
  await dialog.getByLabel('Address').fill('Rua das Flores 12');
  await dialog.getByRole('button', { name: /More details/ }).click();
  await dialog.getByLabel('Booking reference').fill('BK-4471');
  await dialog.getByLabel('Phone').fill('+351 22 000 0000');
  await capture(page, { path: testInfo.outputPath('plan-stay-form.png') });
  await dialog.getByRole('button', { name: 'Add to plan' }).click();
  await expect(dialog).toHaveCount(0);

  const post = requests.find((r) => r.path.endsWith('/plan_items') && r.method === 'POST');
  expect(post.body).toMatchObject({
    kind: 'stays', title: 'Casa do Porto', start_date: '2026-09-07', start_time: '15:00', end_date: '2026-09-09',
    end_time: '10:00', location: 'Rua das Flores 12', confirmation: 'BK-4471', details: { phone: '+351 22 000 0000' }, trip_id: trip.id,
  });
  await expect(page.getByRole('region', { name: 'Day 5, Mon, Sep 7' })).toContainText('Check-in · 15:00 · 2 nights');
  await expect(page.getByRole('region', { name: 'Day 6, Tue, Sep 8' })).toContainText('Night 2 of 2');
  await expect(page.getByRole('region', { name: 'Day 7, Wed, Sep 9' })).toContainText('Check-out · 10:00');

  // The floating action starts on today; an arrival before departure on the same day is caught.
  await page.getByRole('button', { name: 'Add to plan' }).click();
  await dialog.getByRole('button', { name: 'Flights' }).click();
  await expect(dialog.getByLabel('Departs date')).toHaveValue('2026-09-05');
  await dialog.getByLabel('Flight', { exact: true }).fill('Lisbon → Funchal');
  await dialog.getByLabel('Departs time').fill('23:00');
  await dialog.getByLabel('Arrives time').fill('00:40');
  await dialog.getByRole('button', { name: 'Add to plan' }).click();
  await expect(dialog.getByText('Arriving the next day? Set the arrival date.')).toBeVisible();
  await dialog.getByLabel('Arrives date').fill('2026-09-06');
  await dialog.getByRole('button', { name: 'Add to plan' }).click();
  await expect(dialog).toHaveCount(0);
  await expect(page.getByRole('region', { name: 'Day 3, Sat, Sep 5' })).toContainText('Departs 23:00');
  await expect(page.getByRole('region', { name: 'Day 4, Sun, Sep 6' })).toContainText('Arrives 00:40');

  // Unsaved changes are protected, as in every other sheet.
  await page.getByRole('button', { name: 'Add an idea for later' }).click();
  await expect(dialog.getByLabel('Starts date')).toHaveValue('');
  await dialog.getByLabel('What', { exact: true }).fill('Fado night');
  await page.keyboard.press('Escape');
  await expect(page.getByText('Discard your changes?')).toBeVisible();
  await page.getByRole('button', { name: 'Discard', exact: true }).click();
  await expect(dialog).toHaveCount(0);

  // Editing one day of a stay edits the stay everywhere it shows.
  await page.getByRole('region', { name: 'Day 6, Tue, Sep 8' }).getByRole('button', { name: /^Casa do Porto/ }).click();
  await expect(dialog.getByLabel('Booking reference')).toHaveValue('BK-4471');
  await dialog.getByLabel("Where you're staying").fill('Casa do Porto Ribeira');
  await dialog.getByRole('button', { name: 'Save changes' }).click();
  await expect(dialog).toHaveCount(0);
  expect(requests.find((r) => r.path.endsWith('/plan_items') && r.method === 'PATCH').body.title).toBe('Casa do Porto Ribeira');
  await expect(page.getByRole('button', { name: /^Casa do Porto Ribeira/ })).toHaveCount(3);

  await page.getByRole('button', { name: /^Casa do Porto Ribeira/ }).first().click();
  await dialog.getByRole('button', { name: 'Remove from plan' }).click();
  await dialog.getByRole('button', { name: 'Remove', exact: true }).click();
  await expect(dialog).toHaveCount(0);
  await expect(page.getByRole('button', { name: /^Casa do Porto/ })).toHaveCount(0);
  expect(requests.some((r) => r.path.endsWith('/plan_items') && r.method === 'DELETE')).toBe(true);
});

test('the trip view is remembered, follows the arrow keys, and suits the trip', async ({ page }) => {
  await mockApp(page, { plan: lisbonPlan });
  await page.goto('/trip/lisbon');
  await page.getByRole('tab', { name: 'Budget' }).click();
  await expect(page).toHaveURL(/view=budget/);
  await expect(page.getByText('Left to spend', { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Add expense' })).toBeVisible();
  await page.reload();
  await expect(page.getByRole('tab', { name: 'Budget' })).toHaveAttribute('aria-selected', 'true');
  await page.getByRole('tab', { name: 'Budget' }).focus();
  await page.keyboard.press('ArrowLeft');
  await expect(page.getByRole('tab', { name: 'Plan' })).toBeFocused();
  await expect(page.getByRole('tab', { name: 'Plan' })).toHaveAttribute('aria-selected', 'true');
  await expect(page.getByRole('button', { name: 'Add to plan' })).toBeVisible();
});

test('a finished trip opens on what it cost; an empty undated plan says what to do', async ({ page }, testInfo) => {
  await mockApp(page, { trip: { start_date: '2026-07-01', end_date: '2026-07-07' } });
  await page.goto('/trip/lisbon');
  await expect(page.getByRole('tab', { name: 'Budget' })).toHaveAttribute('aria-selected', 'true');
  await expect(page.getByText('Total spent', { exact: true })).toBeVisible();

  await mockApp(page, { trip: { start_date: null, end_date: null } });
  await page.goto('/trip/lisbon?view=plan');
  await expect(page.getByText('Nothing planned yet')).toBeVisible();
  await expect(page.getByRole('region', { name: /^Day / })).toHaveCount(0);
  await capture(page, { path: testInfo.outputPath('plan-empty.png'), fullPage: true });
});

test('the plan counts toward the budget, and a plan item is paid in two taps', async ({ page }, testInfo) => {
  const costedPlan = [
    { kind: 'stays', title: 'Hotel Avenida', start_date: '2026-09-03', start_time: '15:00', end_date: '2026-09-06', end_time: '11:00', estimated_cost: 480 },
    { kind: 'activities', title: 'Gulbenkian Museum', start_date: '2026-09-04', start_time: '14:00', estimated_cost: 25, expense_id: 'museum' },
    { kind: 'transport', title: 'Train to Porto', start_date: '2026-09-06', start_time: '12:39', estimated_cost: 32 },
    { kind: 'food', title: 'Fado dinner', start_date: '2026-09-07', start_time: '20:30' },
  ];
  const requests = await mockApp(page, { plan: costedPlan });

  // The trip list knows what is planned but unpaid.
  await page.goto('/');
  await expect(page.locator('a[href="/trip/lisbon"]')).toContainText('€512 more planned');

  await page.locator('a[href="/trip/lisbon"]').click();
  const panel = page.getByRole('region', { name: 'Plan costs' });
  // Spent €360 (the museum's real €30 among it) + €480 + €32 still to pay.
  await expect(panel).toContainText('On course to cost');
  await expect(panel).toContainText('€872.00');
  await expect(panel).toContainText('€360.00 spent · €512.00 still to pay');
  await expect(panel).toContainText('€628.00 left in the €1,500.00 budget');
  await expect(panel.getByRole('meter', { name: 'Budget projected' })).toHaveAttribute('aria-valuetext', '58% of budget projected');
  await expect(page.getByRole('region', { name: 'Day 2, Fri, Sep 4' }).getByRole('button', { name: /^Gulbenkian Museum/ })).toContainText('Paid €30.00');
  const hotelCheckIn = page.getByRole('region', { name: 'Day 1, Thu, Sep 3' }).getByRole('button', { name: /^Hotel Avenida/ });
  await expect(hotelCheckIn).toContainText('est. €480.00');
  await expect(hotelCheckIn).toHaveAccessibleName(/Estimated €480\.00$/);
  await expect(page.getByRole('region', { name: 'Day 2, Fri, Sep 4' }).getByRole('button', { name: /^Hotel Avenida/ })).not.toContainText('€');
  await expect(page.getByRole('button', { name: /^Fado dinner/ })).not.toContainText('€');
  await page.evaluate(() => window.scrollTo(0, 0));
  await capture(page, { path: testInfo.outputPath('plan-costs.png') });

  // Paying for the hotel: the expense form arrives filled in from the plan.
  const dialog = page.getByRole('dialog');
  await page.getByRole('region', { name: 'Day 2, Fri, Sep 4' }).getByRole('button', { name: /^Hotel Avenida/ }).click();
  await expect(dialog.getByLabel('Estimated cost')).toHaveValue('480');
  await dialog.getByRole('button', { name: 'Paid? Log as expense' }).click();
  await expect(dialog.getByLabel('For', { exact: true })).toHaveValue('Hotel Avenida');
  await expect(dialog.getByLabel('Amount', { exact: true })).toHaveValue('480');
  await expect(dialog.getByLabel('Paid in')).toHaveValue('EUR');
  await expect(dialog.getByRole('button', { name: 'Stays' })).toHaveAttribute('aria-pressed', 'true');
  await expect(dialog.getByLabel('Date', { exact: true })).toHaveValue('2026-09-03');
  await dialog.getByLabel('Amount', { exact: true }).fill('495');
  await capture(page, { path: testInfo.outputPath('plan-pay.png') });
  await dialog.getByRole('button', { name: 'Add to the ledger' }).click();
  await expect(dialog).toHaveCount(0);

  const expensePost = requests.find((r) => r.path.endsWith('/expenses') && r.method === 'POST');
  expect(expensePost.body).toMatchObject({ title: 'Hotel Avenida', amount: 495, category: 'stays', spent_on: '2026-09-03' });
  const link = requests.find((r) => r.path.endsWith('/plan_items') && r.method === 'PATCH');
  expect(link.body).toEqual({ expense_id: 'new-6' });
  // No change was made to the hotel itself, so it was not written before paying.
  expect(requests.filter((r) => r.path.endsWith('/plan_items') && r.method === 'PATCH')).toHaveLength(1);
  await expect(panel).toContainText('€855.00 spent · €32.00 still to pay');
  await expect(page.getByRole('region', { name: 'Day 1, Thu, Sep 3' }).getByRole('button', { name: /^Hotel Avenida/ })).toContainText('Paid €495.00');

  // Once paid, the item says so instead of offering to pay again.
  await page.getByRole('region', { name: 'Day 1, Thu, Sep 3' }).getByRole('button', { name: /^Hotel Avenida/ }).click();
  await expect(dialog).toContainText('Paid · €495.00');
  await expect(dialog.getByRole('button', { name: /Log as expense/ })).toHaveCount(0);
  await page.keyboard.press('Escape');
  await expect(dialog).toHaveCount(0);

  // A new item can be added and paid in one go.
  await page.getByRole('button', { name: 'Add to Mon, Sep 7' }).click();
  await dialog.getByLabel('What', { exact: true }).fill('Tram 28 day pass');
  await dialog.getByLabel('Estimated cost').fill('6.60');
  await dialog.getByRole('button', { name: 'Paid already? Add and log as expense' }).click();
  await expect(dialog.getByLabel('Amount', { exact: true })).toHaveValue('6.6');
  // Sep 7 is still to come, so it is logged as spent today.
  await expect(dialog.getByLabel('Date', { exact: true })).toHaveValue('2026-09-05');
  await dialog.getByRole('button', { name: 'Add to the ledger' }).click();
  await expect(dialog).toHaveCount(0);
  await expect(page.getByRole('button', { name: /^Tram 28 day pass/ })).toContainText('Paid €6.60');

  // In the ledger, the hotel is marked as paying for the plan.
  await page.getByRole('tab', { name: 'Budget' }).click();
  const hotelRow = page.locator('#ledger').getByRole('button', { name: /^Hotel Avenida/ });
  await expect(hotelRow).toContainText('In plan');
  await expect(page.locator('#ledger').getByRole('button', { name: /^Flights to Lisbon/ })).not.toContainText('In plan');

  // Deleting the expense makes the plan item unpaid again, back at its estimate.
  await hotelRow.click();
  await dialog.getByRole('button', { name: 'Delete entry' }).click();
  await dialog.getByRole('button', { name: 'Delete', exact: true }).click();
  await expect(dialog).toHaveCount(0);
  await page.getByRole('tab', { name: 'Plan' }).click();
  await expect(page.getByRole('region', { name: 'Day 1, Thu, Sep 3' }).getByRole('button', { name: /^Hotel Avenida/ })).toContainText('est. €480.00');
  await expect(panel).toContainText('€512.00 still to pay');
});

test('a plan that would break the budget says so', async ({ page }) => {
  await mockApp(page, { trip: { budget: 500 }, plan: [{ kind: 'stays', title: 'Hotel', start_date: '2026-09-06', estimated_cost: 300 }] });
  await page.goto('/trip/lisbon');
  const panel = page.getByRole('region', { name: 'Plan costs' });
  await expect(panel).toContainText('On course to go over budget');
  await expect(panel).toContainText('€160.00 over the €500.00 budget');
  // An invalid estimate is caught before saving.
  await page.getByRole('button', { name: /^Hotel/ }).click();
  await page.getByRole('dialog').getByLabel('Estimated cost').fill('-20');
  await page.getByRole('dialog').getByRole('button', { name: 'Save changes' }).click();
  await expect(page.getByRole('dialog').getByText('Enter an amount, or leave it blank.')).toBeVisible();
});
