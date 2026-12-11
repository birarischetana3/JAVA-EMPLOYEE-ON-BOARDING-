import { api } from '../api.js';
import { errorBox, fillSelect, h, qs, renderShell, requireAuth, showFieldErrors, toast, withBusy } from '../components.js';

requireAuth(['HR']);
const id = qs('id');
renderShell(id ? 'Edit Employee' : 'Register Employee', id ? '/employees.html' : '/employee-form.html');

const form = document.getElementById('empForm');
const alertBox = document.getElementById('formAlert');
const FIELDS = ['fullName', 'email', 'contactNumber', 'dateOfBirth', 'gender', 'address', 'educationalQualification',
  'departmentId', 'designation', 'dateOfJoining', 'employmentType'];

async function init() {
  try {
    fillSelect(form.departmentId, await api('/departments'), 'id', 'name');
    if (id) {
      const e = await api(`/employees/${id}`);
      for (const f of FIELDS) {
        if (f === 'departmentId') form.departmentId.value = e.department ? e.department.id : '';
        else form.elements[f].value = e[f] ?? '';
      }
    } else {
      form.dateOfJoining.value = new Date().toISOString().slice(0, 10);
    }
  } catch (err) {
    errorBox(alertBox, err);
  }
}

form.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  alertBox.replaceChildren();
  showFieldErrors(form, {});
  if (!form.checkValidity()) {
    form.classList.add('was-validated');
    return;
  }
  const payload = {};
  for (const f of FIELDS) payload[f] = form.elements[f].value.trim() || null;
  payload.departmentId = payload.departmentId ? Number(payload.departmentId) : null;

  await withBusy(document.getElementById('saveBtn'), async () => {
    try {
      if (id) {
        await api(`/employees/${id}`, { method: 'PUT', body: payload });
        toast('Employee updated');
        window.location.href = `/employee.html?id=${id}`;
      } else {
        const res = await api('/employees', { method: 'POST', body: payload });
        document.getElementById('credCode').textContent = res.employee.employeeCode;
        document.getElementById('credEmail').textContent = res.loginEmail;
        document.getElementById('credPass').textContent = res.temporaryPassword;
        document.getElementById('credGo').href = `/employee.html?id=${res.employee.id}`;
        new bootstrap.Modal(document.getElementById('credModal'), { backdrop: 'static' }).show();
      }
    } catch (err) {
      form.classList.remove('was-validated');
      showFieldErrors(form, err.fieldErrors);
      alertBox.replaceChildren(h('div', { class: 'alert alert-danger', text: err.message }));
    }
  });
});

init();
