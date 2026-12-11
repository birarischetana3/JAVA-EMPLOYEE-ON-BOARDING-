// API client: adds the JWT, turns error responses into ApiError, handles expired sessions.
const TOKEN_KEY = 'eos.token';
const USER_KEY = 'eos.user';
const DEBUG = false; // set true to log every API call in the browser console

export const session = {
  get token() { return sessionStorage.getItem(TOKEN_KEY); },
  get user() {
    const raw = sessionStorage.getItem(USER_KEY);
    return raw ? JSON.parse(raw) : null;
  },
  save(login) {
    sessionStorage.setItem(TOKEN_KEY, login.token);
    sessionStorage.setItem(USER_KEY, JSON.stringify({
      email: login.email, role: login.role, employeeId: login.employeeId,
      displayName: login.displayName, mustChangePassword: login.mustChangePassword,
      expiresAt: login.expiresAt,
    }));
  },
  update(patch) {
    const u = this.user;
    if (u) sessionStorage.setItem(USER_KEY, JSON.stringify({ ...u, ...patch }));
  },
  clear() {
    sessionStorage.removeItem(TOKEN_KEY);
    sessionStorage.removeItem(USER_KEY);
  },
  isValid() {
    const u = this.user;
    return !!(this.token && u && new Date(u.expiresAt) > new Date());
  },
};

export class ApiError extends Error {
  constructor(status, message, fieldErrors = {}) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors || {};
  }
}

/**
 * api('/employees', { method: 'POST', body: {...} })   -> parsed JSON
 * api('/employees/1/documents', { method: 'POST', form: FormData })
 * api('/reports/employees?format=csv', { raw: true }) -> Response
 */
export async function api(path, { method = 'GET', body, form, raw = false } = {}) {
  const headers = {};
  if (session.token) headers.Authorization = `Bearer ${session.token}`;
  let payload;
  if (form) {
    payload = form;
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }
  if (DEBUG) console.debug('[DEBUG][api] ->', method, path, body ?? '');

  let res;
  try {
    res = await fetch(`/api${path}`, { method, headers, body: payload });
  } catch (e) {
    throw new ApiError(0, 'Cannot reach the server. Check your connection.');
  }
  if (DEBUG) console.debug('[DEBUG][api] <-', res.status, path);

  if (res.status === 401 && path !== '/auth/login') {
    session.clear();
    window.location.href = '/login.html?expired=1';
    throw new ApiError(401, 'Session expired');
  }
  if (!res.ok) {
    let msg = `Request failed (${res.status})`;
    let fields = {};
    try {
      const err = await res.json();
      msg = err.message || msg;
      fields = err.fieldErrors || {};
    } catch { /* non-JSON error body */ }
    if (res.status === 403 && msg.startsWith('Request failed')) msg = 'You do not have permission to do that.';
    throw new ApiError(res.status, msg, fields);
  }
  if (raw) return res;
  if (res.status === 204) return null;
  const type = res.headers.get('Content-Type') || '';
  return type.includes('application/json') ? res.json() : res.text();
}

/** Downloads a protected file (needs the Authorization header, so a plain link won't work). */
export async function downloadFile(path, fallbackName = 'download') {
  const res = await api(path, { raw: true });
  const blob = await res.blob();
  const cd = res.headers.get('Content-Disposition') || '';
  const match = /filename\*=UTF-8''([^;]+)|filename="([^"]+)"/i.exec(cd);
  const name = match ? decodeURIComponent(match[1] || match[2]) : fallbackName;
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
