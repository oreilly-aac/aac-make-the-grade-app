// Theme resolution, on each page load:
//   1. ?theme=dark or ?theme=light in the URL wins for this load;
//   2. else the user's stored choice in localStorage (key mtg-theme);
//   3. else the theme from GET /ui-config.json (the Helm value global.ui.theme);
//   4. else light.
// The theme is applied as data-theme on <html>; styles.css does the rest.

const STORAGE_KEY = 'mtg-theme';

function valid(value) {
  return value === 'light' || value === 'dark' ? value : null;
}

function fromQuery() {
  try {
    return valid(new URLSearchParams(window.location.search).get('theme'));
  } catch {
    return null;
  }
}

function fromStorage() {
  try {
    return valid(window.localStorage.getItem(STORAGE_KEY));
  } catch {
    return null;
  }
}

export function applyTheme(theme) {
  document.documentElement.setAttribute('data-theme', theme);
}

// Synchronous part: query parameter or stored choice. Returns null when the
// page should ask the server for its default.
export function initialTheme() {
  return fromQuery() || fromStorage();
}

// Asynchronous part: the deployment default from /ui-config.json. Anything
// other than "light" or "dark" (empty, unrendered placeholder) means light.
export async function serverTheme() {
  try {
    const res = await fetch('/ui-config.json', { cache: 'no-store' });
    if (!res.ok) return 'light';
    const config = await res.json();
    return valid(config && config.theme) || 'light';
  } catch {
    return 'light';
  }
}

export function storeTheme(theme) {
  try {
    window.localStorage.setItem(STORAGE_KEY, theme);
  } catch {
    // Storage may be unavailable (private mode); the toggle still works for this page.
  }
}
