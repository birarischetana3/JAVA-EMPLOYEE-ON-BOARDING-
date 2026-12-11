import { api } from '../api.js';
import { badge, emptyState, errorBox, fillSelect, h, icon, renderShell, requireAuth, showFieldErrors, toast, withBusy } from '../components.js';

requireAuth(['HR']);
renderShell('Departments', '/departments.html');

const body = document.getElementById('deptBody');
const form = document.getElementById('deptForm');
const mgrModal = new bootstrap.Modal(document.getElementById('mgrModal'));
const mgrForm = document.getElementById('mgrForm');
let currentDept = null;

async function load() {
  body.replaceChildren(h('tr', {}, h('td', { colspan: 5, class: 'text-center py-4' }, h('div', { class: 'spinner-border text-primary' }))));
  try {
    const depts = await api('/departments');
    body.replaceChildren(...(depts.length ? depts.map(row) : [h('tr', {}, h('td', { colspan: 5 }, emptyState('No departments')))]));
  } catch (err) {
    body.replaceChildren(h('tr', {}, h('td', { colspan: 5 }, h('div'))));
    errorBox(body.querySelector('div'), err);
  }
}

function row(d) {
  return h('tr', {},
    h('td', {}, h('div', { class: 'fw-semibold', text: d.name }), d.description ? h('small', { class: 'text-muted', text: d.description }) : null),
    h('td', { text: d.managerName || '—' }),
    h('td', { class: 'text-end' }, h('a', { href: `/employees.html?departmentId=${d.id}`, text: d.employeeCount })),
    h('td', {}, badge(d.active ? 'ACTIVE' : 'INACTIVE')),
    h('td', { class: 'text-end' }, h('div', { class: 'btn-group btn-group-sm' },
      h('button', { class: 'btn btn-outline-secondary', type: 'button', title: 'Edit', onclick: () => edit(d) }, icon('pencil')),
      h('button', { class: 'btn btn-outline-primary', type: 'button', title: 'Assign manager', onclick: () => openManager(d) }, icon('person-badge')))));
}

function edit(d) {
  form.id.value = d.id;
  form.name.value = d.name;
  form.description.value = d.description || '';
  form.active.checked = d.active;
  document.getElementById('deptFormTitle').textContent = `Edit · ${d.name}`;
  document.getElementById('deptCancel').classList.remove('d-none');
}

function resetForm() {
  form.reset();
  form.id.value = '';
  showFieldErrors(form, {});
  document.getElementById('deptFormTitle').textContent = 'Create department';
  document.getElementById('deptCancel').classList.add('d-none');
}
document.getElementById('deptCancel').addEventListener('click', resetForm);

form.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  if (!form.checkValidity()) { form.classList.add('was-validated'); return; }
  const payload = { name: form.name.value.trim(), description: form.description.value.trim(), active: form.active.checked };
  await withBusy(document.getElementById('deptSave'), async () => {
    try {
      if (form.id.value) await api(`/departments/${form.id.value}`, { method: 'PUT', body: payload });
      else await api('/departments', { method: 'POST', body: payload });
      toast('Department saved');
      form.classList.remove('was-validated');
      resetForm();
      load();
    } catch (err) {
      showFieldErrors(form, err.fieldErrors);
      toast(err.message, 'danger');
    }
  });
});

async function openManager(d) {
  currentDept = d;
  document.getElementById('mgrDept').textContent = d.name;
  try {
    const page = await api(`/employees?departmentId=${d.id}&status=ACTIVE&size=100&sort=fullName&dir=asc`);
    if (!page.content.length) {
      toast(`Allocate employees to ${d.name} first`, 'warning');
      return;
    }
    fillSelect(mgrForm.employeeId, page.content, 'id', (e) => `${e.fullName} (${e.employeeCode})`, false);
    mgrForm.title.value = '';
    mgrModal.show();
  } catch (err) {
    toast(err.message, 'danger');
  }
}

mgrForm.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  await withBusy(document.getElementById('mgrSave'), async () => {
    try {
      const m = await api(`/departments/${currentDept.id}/manager`, {
        method: 'POST', body: { employeeId: Number(mgrForm.employeeId.value), title: mgrForm.title.value.trim() || null },
      });
      toast(`${m.name} now manages ${m.departmentName}`);
      mgrModal.hide();
      load();
    } catch (err) {
      toast(err.message, 'danger');
    }
  });
});

load();
