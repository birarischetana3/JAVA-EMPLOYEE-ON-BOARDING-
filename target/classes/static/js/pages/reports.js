import { api, downloadFile } from '../api.js';
import { badge, emptyState, errorBox, fillSelect, fmtDate, h, pretty, renderShell, requireAuth, toast, withBusy } from '../components.js';

const user = requireAuth(['HR', 'MANAGER']);
const isHr = user.role === 'HR';
renderShell('Reports', '/reports.html');

const form = document.getElementById('repForm');
const body = document.getElementById('repBody');
const PREVIEW_LIMIT = 200;

if (isHr) {
  api('/departments').then((ds) => fillSelect(form.departmentId, ds, 'id', 'name'));
  document.getElementById('deptRepCard').classList.remove('d-none');
  loadDeptReport();
} else {
  document.getElementById('r_deptCol').classList.add('d-none');
}

function params() {
  const p = new URLSearchParams();
  for (const n of ['q', 'departmentId', 'status', 'joinedFrom', 'joinedTo']) {
    const v = form.elements[n].value.trim();
    if (v) p.set(n, v);
  }
  return p;
}

async function preview() {
  body.replaceChildren(h('tr', {}, h('td', { colspan: 9, class: 'text-center py-4' }, h('div', { class: 'spinner-border text-primary' }))));
  try {
    const rows = await api(`/reports/employees?${params()}`);
    document.getElementById('repCount').textContent =
      `${rows.length} employee(s)${rows.length > PREVIEW_LIMIT ? ` · showing first ${PREVIEW_LIMIT}, export CSV for all` : ''}`;
    body.replaceChildren(...(rows.length ? rows.slice(0, PREVIEW_LIMIT).map((r) => h('tr', {},
      h('td', { text: r.employeeCode }), h('td', { text: r.fullName }), h('td', { text: r.email }),
      h('td', { text: r.department || '—' }), h('td', { text: r.designation }), h('td', { text: pretty(r.employmentType) }),
      h('td', { text: fmtDate(r.dateOfJoining) }), h('td', {}, badge(r.status)), h('td', {}, badge(r.onboardingStatus))))
      : [h('tr', {}, h('td', { colspan: 9 }, emptyState('No employees match these filters')))]));
  } catch (err) {
    body.replaceChildren(h('tr', {}, h('td', { colspan: 9 }, h('div'))));
    errorBox(body.querySelector('div'), err);
  }
}

async function loadDeptReport() {
  const tbody = document.getElementById('deptRepBody');
  try {
    const rows = await api('/reports/departments');
    const num = (v) => h('td', { class: 'text-end', text: v });
    tbody.replaceChildren(...rows.map((r) => h('tr', {},
      h('td', { text: r.department }), h('td', { text: r.manager || '—' }), num(r.total), num(r.active), num(r.inactive),
      num(r.onboardingCompleted), num(r.onboardingInProgress), num(r.documentsPending))));
  } catch (err) {
    tbody.replaceChildren(h('tr', {}, h('td', { colspan: 8 }, h('div'))));
    errorBox(tbody.querySelector('div'), err);
  }
}

form.addEventListener('submit', (ev) => { ev.preventDefault(); preview(); });

document.getElementById('csvBtn').addEventListener('click', (ev) => withBusy(ev.currentTarget, async () => {
  const p = params();
  p.set('format', 'csv');
  try {
    await downloadFile(`/reports/employees?${p}`, 'employee-directory.csv');
  } catch (err) {
    toast(err.message, 'danger');
  }
}));

document.getElementById('deptCsvBtn').addEventListener('click', (ev) => withBusy(ev.currentTarget, async () => {
  try {
    await downloadFile('/reports/departments?format=csv', 'department-report.csv');
  } catch (err) {
    toast(err.message, 'danger');
  }
}));

preview();
