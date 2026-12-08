// Opens the built page in headless Chromium, plays a few clicks, checks for errors, writes screenshots.
const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const b = await chromium.launch();
  const pg = await b.newPage({ viewport: { width: 1180, height: 900 }, deviceScaleFactor: 1 });
  const errs = [];
  pg.on('pageerror', e => errs.push(String(e)));
  pg.on('console', m => { if (m.type() === 'error') errs.push(m.text()); });
  await pg.goto('file://' + path.resolve(__dirname, '../web/sovereigns-stratagem.html'));
  await pg.waitForSelector('.pc');
  const sq = (n) => pg.locator('.sq[data-sq="' + n + '"]');
  // White pikeman at A3 (square 22) -> A4 (33)
  await sq(22).click();
  await pg.waitForSelector('.sq.go');
  await pg.screenshot({ path: process.argv[2] || '/tmp/ss_sel.png' });
  await sq(33).click();
  await pg.waitForFunction(() => document.getElementById('turn').textContent.startsWith('Black'));
  // typed move for Black
  await pg.fill('#typed', 'fa8'); await pg.press('#typed', 'Enter');
  await pg.waitForFunction(() => document.getElementById('turn').textContent.startsWith('White'));
  console.log('record:', await pg.textContent('#rec'));
  console.log('turn  :', await pg.textContent('#turn'));
  // drop via barracks card
  await pg.locator('.card:not(.off)').first().click();
  console.log('drop targets:', await pg.locator('.sq.go').count());
  await pg.screenshot({ path: process.argv[3] || '/tmp/ss_drop.png' });
  await pg.locator('.sq.go').first().click();
  await pg.waitForFunction(() => document.getElementById('turn').textContent.startsWith('Black'));
  const rec = await pg.textContent('#rec');
  if (!/@/.test(rec)) { errs.push('drop was not recorded: ' + rec); }
  console.log('after drop:', rec);
  await pg.click('#bundo');
  await pg.waitForFunction(() => document.getElementById('turn').textContent.startsWith('White'));
  await pg.setViewportSize({ width: 390, height: 844 });
  await pg.screenshot({ path: '/tmp/ss_mobile.png', fullPage: true });
  console.log('errors:', JSON.stringify(errs));
  await b.close();
  process.exit(errs.length ? 1 : 0);
})();
