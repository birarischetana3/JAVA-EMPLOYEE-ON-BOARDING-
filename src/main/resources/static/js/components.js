// Reusable UI components. All user data is inserted with textContent (via h()), never innerHTML,
// so names like "<script>" are shown as text instead of running (XSS protection).
import { session } from './api.js';

/** h('div', {class: 'x', onclick: fn}, 'text', childNode) -> element */
export function h(tag, attrs = {}, ...children) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === null || v === undefined || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'text') el.textContent = v;
    else if (k === 'dataset') Object.assign(el.dataset, v);
    else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2), v);
    else if (v === true) el.setAttribute(k, '');
    else el.setAttribute(k, String(v));
  }
  for (const c of children.flat()) {
    if (c === null || c === undefined || c === false) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
  return el;
}

export const icon = (name) => h('i', { class: `bi bi-${name}`, 'aria-hidden': 'true' });

const HOME = { HR: '/index.html', MANAGER: '/employees.html', EMPLOYEE: '/employee.html' };
export const homeFor = (role) => HOME[role] || '/login.html';

const NAV = [
  { href: '/index.html', label: 'Dashboard', icon: 'speedometer2', roles: ['HR'] },
  { href: '/employees.html', label: 'Employees', icon: 'people', roles: ['HR'] },
  { href: '/employees.html', label: 'My Team', icon: 'people', roles: ['MANAGER'] },
  { href: '/employee-form.html', label: 'Register Employee', icon: 'person-plus', roles: ['HR'] },
  { href: '/departments.html', label: 'Departments', icon: 'diagram-3', roles: ['HR'] },
  { href: '/onboarding.html', label: 'Onboarding', icon: 'list-check', roles: ['HR', 'MANAGER'] },
  { href: '/reports.html', label: 'Reports', icon: 'file-earmark-bar-graph', roles: ['HR', 'MANAGER'] },
  { href: '/employee.html', label: 'My Profile', icon: 'person-badge', roles: ['MANAGER', 'EMPLOYEE'] },
  { href: '/account.html', label: 'Account', icon: 'shield-lock', roles: ['HR', 'MANAGER', 'EMPLOYEE'] },
];

/** Redirects to login if not signed in (or to the user's home if their role isn't allowed here). */
export function requireAuth(roles = null) {
  if (!session.isValid()) {
    session.clear();
    window.location.href = '/login.html';
    throw new Error('redirecting');
  }
  const user = session.user;
  if (user.mustChangePassword && !location.pathname.endsWith('/account.html')) {
    window.location.href = '/account.html?first=1';
    throw new Error('redirecting');
  }
  if (roles && !roles.includes(user.role)) {
    window.location.href = homeFor(user.role);
    throw new Error('redirecting');
  }
  return user;
}

/** Builds sidebar + top bar. `active` is the nav href to highlight. */
export function renderShell(title, active) {
  const user = session.user;
  const sidebar = document.getElementById('sidebar');
  sidebar.replaceChildren(
    h('div', { class: 'brand' }, icon('buildings'), ' Employee Onboarding', h('small', { text: 'Workforce Management System' })),
    h('nav', { class: 'nav flex-column' },
      NAV.filter((n) => n.roles.includes(user.role)).map((n) =>
        h('a', { class: `nav-link${n.href === active ? ' active' : ''}`, href: n.href }, icon(n.icon), n.label))),
  );
  const top = document.getElementById('topbar');
  top.replaceChildren(
    h('div', { class: 'd-flex align-items-center gap-2' },
      h('button', { id: 'menuToggle', class: 'btn btn-outline-secondary btn-sm', type: 'button', 'aria-label': 'Toggle menu',
        onclick: () => sidebar.classList.toggle('open') }, icon('list')),
      h('h1', { text: title })),
    h('div', { class: 'd-flex align-items-center gap-3' },
      h('span', { class: 'text-muted small d-none d-sm-inline' }, icon('person-circle'), ` ${user.displayName} `,
        h('span', { class: 'badge text-bg-light border', text: user.role })),
      h('button', { class: 'btn btn-outline-danger btn-sm', type: 'button', onclick: logout }, icon('box-arrow-right'), ' Logout')),
  );
  document.title = `${title} · Employee Onboarding`;
}

export function logout() {
  session.clear();
  window.location.href = '/login.html';
}

export function toast(message, variant = 'success') {
  const box = document.getElementById('toasts');
  const t = h('div', { class: `toast align-items-center text-bg-${variant} border-0`, role: 'alert', 'aria-live': 'assertive' },
    h('div', { class: 'd-flex' },
      h('div', { class: 'toast-body', text: message }),
      h('button', { type: 'button', class: 'btn-close btn-close-white me-2 m-auto', 'data-bs-dismiss': 'toast', 'aria-label': 'Close' })));
  box.append(t);
  const bsToast = new bootstrap.Toast(t, { delay: variant === 'danger' ? 6000 : 3500 });
  t.addEventListener('hidden.bs.toast', () => t.remove());
  bsToast.show();
}

export function loading(container, text = 'Loading…') {
  container.replaceChildren(h('div', { class: 'loading-block' },
    h('div', { class: 'spinner-border text-primary mb-2', role: 'status' }), h('div', { text })));
}

export function errorBox(container, err) {
  container.replaceChildren(h('div', { class: 'alert alert-danger' }, icon('exclamation-triangle'), ' ', err.message || String(err)));
}

export function emptyState(text) {
  return h('div', { class: 'text-center text-muted py-4' }, icon('inbox'), h('div', { text }));
}

const BADGE = {
  ACTIVE: 'success', INACTIVE: 'secondary', COMPLETED: 'success', IN_PROGRESS: 'warning',
  PENDING: 'warning', VERIFIED: 'success', REJECTED: 'danger',
};
export function badge(value) {
  if (!value) return h('span', { class: 'text-muted', text: '—' });
  return h('span', { class: `badge text-bg-${BADGE[value] || 'light'}`, text: pretty(value) });
}

export function progress(percent) {
  const bar = h('div', { class: `progress-bar ${percent === 100 ? 'bg-success' : ''}`, role: 'progressbar',
    'aria-valuenow': percent, 'aria-valuemin': 0, 'aria-valuemax': 100 });
  bar.style.width = `${percent}%`;
  return h('div', { class: 'd-flex align-items-center gap-2' },
    h('div', { class: 'progress flex-grow-1', style: null }, bar),
    h('small', { class: 'text-muted', text: `${percent}%` }));
}

/** Horizontal bar list, e.g. department-wise counts. */
export function barList(items) {
  const max = Math.max(1, ...items.map((i) => i.count));
  return h('div', {}, items.map((i) => {
    const fill = h('div', { class: 'bar-fill' });
    fill.style.width = `${(i.count / max) * 100}%`;
    return h('div', { class: 'bar-row' },
      h('div', { class: 'bar-label', title: i.name, text: pretty(i.name) }),
      h('div', { class: 'bar-track' }, fill),
      h('div', { class: 'bar-count', text: i.count }));
  }));
}

export function pagination(container, page, onPage) {
  container.replaceChildren();
  if (page.totalPages <= 1) {
    container.append(h('small', { class: 'text-muted', text: `${page.totalElements} record(s)` }));
    return;
  }
  const item = (label, target, disabled, active = false) =>
    h('li', { class: `page-item${disabled ? ' disabled' : ''}${active ? ' active' : ''}` },
      h('button', { class: 'page-link', type: 'button', onclick: () => !disabled && onPage(target) }, label));
  const ul = h('ul', { class: 'pagination pagination-sm mb-0' });
  ul.append(item('«', page.page - 1, page.page === 0));
  const start = Math.max(0, page.page - 2);
  const end = Math.min(page.totalPages - 1, start + 4);
  for (let p = start; p <= end; p++) ul.append(item(String(p + 1), p, false, p === page.page));
  ul.append(item('»', page.page + 1, page.page >= page.totalPages - 1));
  container.append(h('div', { class: 'd-flex justify-content-between align-items-center w-100' },
    h('small', { class: 'text-muted', text: `${page.totalElements} record(s)` }), h('nav', {}, ul)));
}

/** Marks inputs red and shows the server's message under each invalid field. */
export function showFieldErrors(form, fieldErrors = {}) {
  form.querySelectorAll('.is-invalid').forEach((el) => el.classList.remove('is-invalid'));
  form.querySelectorAll('.invalid-feedback.server').forEach((el) => el.remove());
  for (const [field, msg] of Object.entries(fieldErrors)) {
    const input = form.elements[field];
    if (!input) continue;
    input.classList.add('is-invalid');
    input.after(h('div', { class: 'invalid-feedback server', text: msg }));
  }
}

/** Disables a button and shows a spinner while `fn` runs. */
export async function withBusy(button, fn) {
  const original = [...button.childNodes];
  button.disabled = true;
  button.replaceChildren(h('span', { class: 'spinner-border spinner-border-sm me-1' }), 'Working…');
  try {
    return await fn();
  } finally {
    button.disabled = false;
    button.replaceChildren(...original);
  }
}

export function pretty(v) {
  if (v === null || v === undefined) return '—';
  return String(v).replace(/_/g, ' ').toLowerCase().replace(/(^|\s)\S/g, (c) => c.toUpperCase());
}

export function fmtDate(iso) {
  if (!iso) return '—';
  const d = new Date(iso.length === 10 ? `${iso}T00:00:00` : iso);
  return d.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
}

export function fmtDateTime(iso) {
  if (!iso) return '—';
  return new Date(iso).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });
}

export function fmtSize(bytes) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}

export function qs(name) {
  return new URLSearchParams(location.search).get(name);
}

/** Fills a <select> with options; keeps the first placeholder option if present. */
export function fillSelect(select, items, valueKey, labelKey, keepFirst = true) {
  const first = keepFirst ? select.options[0] : null;
  select.replaceChildren(...(first ? [first] : []),
    ...items.map((i) => h('option', { value: i[valueKey], text: typeof labelKey === 'function' ? labelKey(i) : i[labelKey] })));
}
