import { api } from '../api.js';
import {
  badge, emptyState, errorBox, fillSelect, fmtDate, h, icon, pagination, progress, qs, renderShell, requireAuth, toast,
} from '../components.js';

const user = requireAuth(['HR', 'MANAGER']);
const isHr = user.role === 'HR';
renderShell(isHr ? 'Employees' : 'My Team', '/employees.html');

const form = document.getElementById('filterForm');
const body = document.getElementById('empBody');
const pager = document.getElementById('pager');
const state = { page: 0, size: 10, sort: 'createdAt', dir: 'desc' };

if (isHr) {
  api('/departments').then((ds) => {
    fillSelect(form.departmentId, ds, 'id', 'name');
    if (qs('departmentId')) form.departmentId.value = qs('departmentId');
  });
} else {
  document.getElementById('deptCol').classList.add('d-none'); // managers are always scoped to their department
}
if (qs('departmentId')) form.departmentId.value = qs('departmentId');

function params() {
  const p = new URLSearchParams();
  for (const name of ['q', 'departmentId', 'status', 'onboardingStatus', 'joinedFrom', 'joinedTo']) {
    const v = form.elements[name].value.trim();
    if (v) p.set(name, v);
  }
  p.set('page', state.page);
  p.set('size', state.size);
  p.set('sort', state.sort);
  p.set('dir', state.dir);
  return p;
}

async function load() {
  body.replaceChildren(h('tr', {}, h('td', { colspan: 8, class: 'text-center py-4' }, h('div', { class: 'spinner-border text-primary' }))));
  try {
    const page = await api(`/employees?${params()}`);
    body.replaceChildren(...(page.content.length ? page.content.map(row) : [h('tr', {}, h('td', { colspan: 8 }, emptyState('No employees match these filters')))]));
    pagination(pager, page, (p) => { state.page = p; load(); });
  } catch (err) {
    body.replaceChildren(h('tr', {}, h('td', { colspan: 8 }, h('div', { class: 'p-2' }))));
    errorBox(body.querySelector('div'), err);
  }
}

function row(e) {
  const actions = h('div', { class: 'btn-group btn-group-sm' },
    h('a', { class: 'btn btn-outline-primary', href: `/employee.html?id=${e.id}`, title: 'View profile' }, icon('eye')));
  if (isHr) {
    actions.append(h('a', { class: 'btn btn-outline-secondary', href: `/employee-form.html?id=${e.id}`, title: 'Edit' }, icon('pencil')));
    if (e.status === 'ACTIVE') {
      actions.append(h('button', { class: 'btn btn-outline-danger', type: 'button', title: 'Deactivate', onclick: () => deactivate(e) }, icon('person-x')));
    }
  }
  return h('tr', {},
    h('td', {}, h('a', { href: `/employee.html?id=${e.id}`, text: e.employeeCode })),
    h('td', {}, h('div', { text: e.fullName }), h('small', { class: 'text-muted', text: e.email })),
    h('td', { text: e.departmentName || '—' }),
    h('td', { text: e.designation }),
    h('td', { text: fmtDate(e.dateOfJoining) }),
    h('td', {}, badge(e.status)),
    h('td', {}, progress(e.onboardingPercent)),
    h('td', { class: 'text-end' }, actions));
}

async function deactivate(e) {
  if (!confirm(`Deactivate ${e.fullName} (${e.employeeCode})? Their login will be disabled.`)) return;
  try {
    await api(`/employees/${e.id}`, { method: 'DELETE' });
    toast(`${e.fullName} deactivated`);
    load();
  } catch (err) {
    toast(err.message, 'danger');
  }
}

form.addEventListener('submit', (ev) => { ev.preventDefault(); state.page = 0; load(); });
document.querySelectorAll('th.sortable').forEach((th) => th.addEventListener('click', () => {
  const field = th.dataset.sort;
  state.dir = state.sort === field && state.dir === 'asc' ? 'desc' : 'asc';
  state.sort = field;
  document.querySelectorAll('th.sortable i').forEach((i) => i.remove());
  th.append(' ', icon(state.dir === 'asc' ? 'sort-up' : 'sort-down'));
  load();
}));

load();
