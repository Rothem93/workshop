/*
 * TODO-231: light/dark theme toggle.
 *
 * jsdom does not implement window.matchMedia, so the OS preference is simulated with a
 * small stub whose `change` listeners the tests can fire.
 */
const fs = require('fs');
const path = require('path');
const { loadApp, requireApp, APP_PATH } = require('./setup/loadApp');

const CSS_PATH = path.join(path.dirname(APP_PATH), 'style.css');
const STORAGE_KEY = 'ops-dashboard-theme';

function stubMatchMedia(matches) {
  const listeners = [];
  const mql = {
    matches,
    media: '(prefers-color-scheme: dark)',
    addEventListener: (type, fn) => listeners.push(fn),
    removeEventListener: () => {}
  };
  window.matchMedia = jest.fn(() => mql);
  return {
    fire(nowDark) {
      mql.matches = nowDark;
      listeners.forEach((fn) => fn({ matches: nowDark }));
    }
  };
}

function theme(document) {
  return document.documentElement.getAttribute('data-theme');
}

function toggle(document) {
  return document.getElementById('theme-toggle');
}

/** Rule blocks of a stylesheet as { selector, body }, comments removed. */
function cssBlocks(css) {
  const blocks = [];
  const re = /([^{}]+)\{([^{}]*)\}/g;
  let match;
  const clean = css.replace(/\/\*[\s\S]*?\*\//g, '');
  while ((match = re.exec(clean)) !== null) {
    blocks.push({ selector: match[1].trim(), body: match[2] });
  }
  return blocks;
}

function isVariableBlock(block) {
  return block.selector.includes(':root') || block.selector.includes('[data-theme');
}

function variableNames(body) {
  return (body.match(/--[a-z0-9-]+(?=\s*:)/g) || []).sort();
}

const COLOUR_LITERAL = /#[0-9a-fA-F]{3}(?:[0-9a-fA-F]{3})?(?:[0-9a-fA-F]{2})?\b|\b(?:rgba?|hsla?)\(/;

beforeEach(() => {
  window.localStorage.clear();
  document.documentElement.removeAttribute('data-theme');
  delete window.matchMedia;
});

afterEach(() => {
  jest.restoreAllMocks();
});

describe('resolveTheme', () => {
  const { resolveTheme } = requireApp();

  test('a valid stored choice wins over the OS preference', () => {
    expect(resolveTheme('light', true)).toBe('light');
    expect(resolveTheme('dark', false)).toBe('dark');
  });

  test('with nothing stored it follows the OS preference', () => {
    expect(resolveTheme(null, true)).toBe('dark');
    expect(resolveTheme(null, false)).toBe('light');
  });

  test('an invalid stored value is ignored', () => {
    expect(resolveTheme('purple', true)).toBe('dark');
    expect(resolveTheme('', false)).toBe('light');
  });
});

describe('default theme (nothing stored)', () => {
  test('follows a dark OS preference', async () => {
    stubMatchMedia(true);
    const { document } = await loadApp();
    expect(theme(document)).toBe('dark');
  });

  test('follows a light OS preference', async () => {
    stubMatchMedia(false);
    const { document } = await loadApp();
    expect(theme(document)).toBe('light');
  });

  test('is light when the browser cannot report a preference', async () => {
    const { document } = await loadApp();
    expect(theme(document)).toBe('light');
  });

  test('a stored choice wins over the OS preference', async () => {
    stubMatchMedia(true);
    window.localStorage.setItem(STORAGE_KEY, 'light');
    const { document } = await loadApp();
    expect(theme(document)).toBe('light');
  });

  test('a corrupt stored value is ignored', async () => {
    stubMatchMedia(true);
    window.localStorage.setItem(STORAGE_KEY, 'purple');
    const { document } = await loadApp();
    expect(theme(document)).toBe('dark');
  });
});

describe('theme toggle button (AC-1)', () => {
  test('sits in the header', async () => {
    const { document } = await loadApp();
    expect(document.querySelector('#app-header #theme-toggle')).not.toBeNull();
  });

  test('names the theme you will get, with an icon', async () => {
    const { document } = await loadApp();
    const button = toggle(document);
    expect(button.textContent).toContain('☾');
    expect(button.textContent).toContain('Dark theme');
    expect(button.getAttribute('title')).toBe('Dark theme');
  });

  test('clicking switches to dark and relabels the button', async () => {
    const { document } = await loadApp();
    toggle(document).click();
    expect(theme(document)).toBe('dark');
    expect(toggle(document).textContent).toContain('☀');
    expect(toggle(document).textContent).toContain('Light theme');
    expect(toggle(document).textContent).not.toContain('Dark theme');
  });

  test('clicking again switches back to light', async () => {
    const { document } = await loadApp();
    toggle(document).click();
    toggle(document).click();
    expect(theme(document)).toBe('light');
    expect(toggle(document).textContent).toContain('Dark theme');
  });

  test('works even when the API is down', async () => {
    const { document } = await loadApp({ failing: ['/api/health'] });
    toggle(document).click();
    expect(theme(document)).toBe('dark');
  });
});

describe('persistence (AC-3)', () => {
  test('clicking stores the choice in localStorage', async () => {
    const { document } = await loadApp();
    toggle(document).click();
    expect(window.localStorage.getItem(STORAGE_KEY)).toBe('dark');
    toggle(document).click();
    expect(window.localStorage.getItem(STORAGE_KEY)).toBe('light');
  });

  test('a reload restores the stored theme', async () => {
    stubMatchMedia(false);
    const first = await loadApp();
    toggle(first.document).click();

    const second = await loadApp();
    expect(theme(second.document)).toBe('dark');
    expect(toggle(second.document).textContent).toContain('Light theme');
  });

  test('the toggle still works when localStorage throws', async () => {
    jest.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    jest.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    const { document, app } = await loadApp();
    expect(theme(document)).toBe('light');
    toggle(document).click();
    expect(theme(document)).toBe('dark');
    expect(app.state.error).toBeNull();
  });
});

describe('OS preference changing while the page is open', () => {
  test('is followed while the user has not chosen', async () => {
    const os = stubMatchMedia(false);
    const { document } = await loadApp();
    os.fire(true);
    expect(theme(document)).toBe('dark');
    os.fire(false);
    expect(theme(document)).toBe('light');
  });

  test('is ignored once the user has chosen', async () => {
    const os = stubMatchMedia(false);
    const { document } = await loadApp();
    toggle(document).click();
    toggle(document).click();
    os.fire(true);
    expect(theme(document)).toBe('light');
  });
});

describe('colours live in CSS variables only (AC-2)', () => {
  const css = fs.readFileSync(CSS_PATH, 'utf8');
  const blocks = cssBlocks(css);

  test('app.js contains no colour literals', () => {
    const source = fs.readFileSync(APP_PATH, 'utf8');
    expect(source).not.toMatch(COLOUR_LITERAL);
  });

  test('style.css has a light and a dark variable block defining the same variables', () => {
    const light = blocks.find((b) => b.selector.includes('[data-theme="light"]'));
    const dark = blocks.find((b) => b.selector.includes('[data-theme="dark"]'));
    expect(light).toBeDefined();
    expect(dark).toBeDefined();
    expect(variableNames(light.body).length).toBeGreaterThan(0);
    expect(variableNames(dark.body)).toEqual(variableNames(light.body));
  });

  test('no colour literal appears outside the variable blocks', () => {
    const offenders = blocks
      .filter((b) => !isVariableBlock(b))
      .filter((b) => COLOUR_LITERAL.test(b.body))
      .map((b) => b.selector);
    expect(offenders).toEqual([]);
  });

  test.each([
    ['.chart-svg .bar', 'fill'],
    ['.chart-svg .bar.warn', 'fill'],
    ['.chart-svg .bar-label', 'fill'],
    ['.chart-svg .bar-value', 'fill']
  ])('%s takes its %s from a variable', (selector, property) => {
    const block = blocks.find((b) => b.selector === selector);
    expect(block).toBeDefined();
    expect(block.body).toMatch(new RegExp(property + ':\\s*var\\(--'));
  });
});
