import { api, downloadFile } from '../api.js';
import {
  badge, emptyState, errorBox, fillSelect, fmtDate, fmtDateTime, fmtSize, h, icon, pretty, progress, qs,
  renderShell, requireAuth, showFieldErrors, toast, withBusy,
} from '../components.js';

const user = requireAuth();
const isHr = user.role === 'HR';
const id = Number(qs('id') || user.employeeId);
if (!id) window.location.href = '/employees.html';
const isSelf = id === user.employeeId;
renderShell(isSelf ? 'My Profile' : 'Employee Profile', isSelf ? '/employee.html' : '/employees.html');

const root = document.getElementById('profileRoot');
const grid = document.getElementById('profileGrid');
let employee;

async function loadAll() {
  try {
    employee = await api(`/employees/${id}`);
    root.classList.add('d-none');
    grid.classList.remove('d-none');
    renderProfile();
    if (isHr) setupAssignment();
    if (isSelf && !isHr) setupSelfEdit();
    await Promise.all([loadProgress(), loadDocuments(), loadHistory()]);
  } catch (err) {
    errorBox(root, err);
  }
}

// ------------------------------------------------------------------ profile
function renderProfile() {
  const e = employee;
  const row = (label, value) => [h('dt', { class: 'col-5 text-muted fw-normal', text: label }), h('dd', { class: 'col-7', text: value ?? '—' })];
  document.getElementById('profileCard').replaceChildren(
    h('div', { class: 'd-flex align-items-center gap-3 mb-3' },
      h('div', { class: 'display-6 text-primary' }, icon('person-circle')),
      h('div', {}, h('div', { class: 'h5 mb-0', text: e.fullName }),
        h('div', { class: 'text-muted small', text: `${e.employeeCode} · ${e.designation}` }),
        h('div', { class: 'mt-1 d-flex gap-1' }, badge(e.status), badge(e.onboardingStatus)))),
    h('dl', { class: 'row mb-0 small' },
      row('Email', e.email), row('Contact', e.contactNumber), row('Date of birth', fmtDate(e.dateOfBirth)),
      row('Gender', pretty(e.gender)), row('Address', e.address), row('Qualification', e.educationalQualification),
      row('Department', e.department?.name), row('Reporting manager', e.reportingManager?.name),
      row('Date of joining', fmtDate(e.dateOfJoining)), row('Employment type', pretty(e.employmentType))),
    managerVerificationBlock(e));

  const actions = document.getElementById('profileActions');
  actions.replaceChildren();
  if (isHr) {
    actions.append(h('a', { class: 'btn btn-sm btn-outline-secondary', href: `/employee-form.html?id=${e.id}` }, icon('pencil'), ' Edit'));
    actions.append(e.status === 'ACTIVE'
      ? h('button', { class: 'btn btn-sm btn-outline-danger', type: 'button', onclick: () => setActive(false) }, icon('person-x'), ' Deactivate')
      : h('button', { class: 'btn btn-sm btn-outline-success', type: 'button', onclick: () => setActive(true) }, icon('person-check'), ' Reactivate'));
    document.getElementById('historyCard').classList.remove('d-none');
  }
  document.getElementById('uploadForm').classList.toggle('d-none', !((isSelf || isHr) && e.status === 'ACTIVE'));
}

/** Shows whether the department manager confirmed this employee's details; managers get confirm/withdraw. */
function managerVerificationBlock(e) {
  const status = e.managerVerified
    ? h('div', { class: 'small' }, h('span', { class: 'badge text-bg-success' }, icon('patch-check'), ' Verified by manager'),
      h('div', { class: 'text-muted mt-1', text: `${e.managerVerifiedBy} · ${fmtDateTime(e.managerVerifiedAt)}` }),
      e.managerVerificationNote ? h('div', { class: 'mt-1', text: e.managerVerificationNote }) : null)
    : h('span', { class: 'badge text-bg-light border', text: 'Not yet verified by manager' });
  const canVerify = user.role === 'MANAGER' && !isSelf && e.status === 'ACTIVE';
  const button = canVerify
    ? (e.managerVerified
      ? h('button', { class: 'btn btn-sm btn-outline-warning mt-2', type: 'button', onclick: () => managerVerify(false) }, icon('x-circle'), ' Withdraw verification')
      : h('button', { class: 'btn btn-sm btn-success mt-2', type: 'button', onclick: () => managerVerify(true) }, icon('patch-check'), ' Verify information'))
    : null;
  return h('div', { class: 'border-top pt-3 mt-3' },
    h('div', { class: 'small text-muted mb-1', text: 'Manager verification' }), status, button ? h('div', {}, button) : null);
}

async function managerVerify(verified) {
  let note = null;
  if (verified) {
    note = prompt('Optional note (e.g. "Details checked with employee"):', '');
    if (note === null) return;
  } else if (!confirm('Withdraw your verification of this employee\'s information?')) {
    return;
  }
  try {
    employee = await api(`/employees/${id}/manager-verification`, { method: 'PATCH', body: { verified, note } });
    toast(verified ? 'Information verified' : 'Verification withdrawn', verified ? 'success' : 'warning');
    renderProfile();
  } catch (err) {
    toast(err.message, 'danger');
  }
}

async function setActive(active) {
  if (!active && !confirm(`Deactivate ${employee.fullName}? Their login will be disabled.`)) return;
  try {
    employee = active
      ? await api(`/employees/${id}/reactivate`, { method: 'POST' })
      : await api(`/employees/${id}`, { method: 'DELETE' });
    toast(active ? 'Employee reactivated' : 'Employee deactivated');
    renderProfile();
    loadProgress();
    loadHistory();
  } catch (err) {
    toast(err.message, 'danger');
  }
}

function setupSelfEdit() {
  const form = document.getElementById('selfForm');
  document.getElementById('selfEditCard').classList.remove('d-none');
  form.contactNumber.value = employee.contactNumber;
  form.address.value = employee.address;
  form.educationalQualification.value = employee.educationalQualification;
  form.addEventListener('submit', async (ev) => {
    ev.preventDefault();
    await withBusy(document.getElementById('selfSave'), async () => {
      try {
        employee = await api('/employees/me', {
          method: 'PATCH',
          body: { contactNumber: form.contactNumber.value.trim(), address: form.address.value.trim(),
            educationalQualification: form.educationalQualification.value.trim() },
        });
        showFieldErrors(form, {});
        toast('Profile updated');
        renderProfile();
      } catch (err) {
        showFieldErrors(form, err.fieldErrors);
        toast(err.message, 'danger');
      }
    });
  });
}

async function setupAssignment() {
  const form = document.getElementById('assignForm');
  document.getElementById('assignCard').classList.remove('d-none');
  const [depts, managers] = await Promise.all([api('/departments'), api('/managers')]);
  fillSelect(form.departmentId, depts, 'id', 'name');
  fillSelect(form.reportingManagerId, managers.filter((m) => m.employeeId !== id), 'id', (m) => `${m.name} (${m.departmentName})`);
  form.departmentId.value = employee.department?.id ?? '';
  form.reportingManagerId.value = employee.reportingManager?.id ?? '';
  form.addEventListener('submit', async (ev) => {
    ev.preventDefault();
    await withBusy(document.getElementById('assignSave'), async () => {
      try {
        employee = await api(`/employees/${id}/assignment`, {
          method: 'PATCH',
          body: {
            departmentId: form.departmentId.value ? Number(form.departmentId.value) : null,
            reportingManagerId: form.reportingManagerId.value ? Number(form.reportingManagerId.value) : null,
          },
        });
        toast('Assignment saved');
        renderProfile();
        loadProgress();
        loadHistory();
      } catch (err) {
        toast(err.message, 'danger');
      }
    });
  });
}

// ------------------------------------------------------------------ onboarding
async function loadProgress() {
  const p = await api(`/onboarding/${id}`);
  document.getElementById('onbBar').replaceChildren(progress(p.percentComplete));
  const canRemark = isHr || (user.role === 'MANAGER' && !isSelf);
  document.getElementById('stepper').replaceChildren(...p.tasks.map((t) => {
    const controls = h('div', { class: 'd-flex gap-1 mt-1' });
    if (isHr && employee.status === 'ACTIVE' && t.stage !== 'REGISTRATION') {
      controls.append(t.completed
        ? h('button', { class: 'btn btn-sm btn-outline-warning', type: 'button', onclick: () => patchStage(t.stage, false) }, icon('arrow-counterclockwise'), ' Reopen')
        : h('button', { class: 'btn btn-sm btn-outline-success', type: 'button', onclick: () => patchStage(t.stage, true) }, icon('check2'), ' Mark done'));
    }
    if (canRemark) {
      controls.append(h('button', { class: 'btn btn-sm btn-outline-secondary', type: 'button', onclick: () => addRemark(t) }, icon('chat-left-text'), ' Remarks'));
    }
    return h('li', { class: t.completed ? 'done' : '' },
      h('div', { class: 'step-dot' }, t.completed ? icon('check-lg') : String(t.order)),
      h('div', { class: 'flex-grow-1' },
        h('div', { class: 'fw-semibold', text: t.label }),
        h('div', { class: 'small text-muted', text: t.description }),
        t.completed ? h('div', { class: 'small text-success', text: `Done ${fmtDateTime(t.completedAt)} by ${t.completedBy}` }) : null,
        t.remarks ? h('div', { class: 'small mt-1 p-2 bg-light rounded' }, icon('chat-left-quote'), ` ${t.remarks} `, h('span', { class: 'text-muted', text: `— ${t.remarksBy}` })) : null,
        controls.childNodes.length ? controls : null));
  }));
}

async function patchStage(stage, completed) {
  try {
    await api(`/onboarding/${id}/status`, { method: 'PATCH', body: { stage, completed } });
    toast(completed ? 'Stage completed' : 'Stage reopened');
    employee = await api(`/employees/${id}`);
    renderProfile();
    loadProgress();
  } catch (err) {
    toast(err.message, 'danger');
  }
}

async function addRemark(task) {
  const text = prompt(`Remarks for "${task.label}" (leave empty to clear):`, task.remarks || '');
  if (text === null) return;
  try {
    await api(`/onboarding/${id}/status`, { method: 'PATCH', body: { stage: task.stage, remarks: text } });
    toast('Remarks saved');
    loadProgress();
  } catch (err) {
    toast(err.message, 'danger');
  }
}

// ------------------------------------------------------------------ documents
async function loadDocuments() {
  const docs = await api(`/employees/${id}/documents`);
  const body = document.getElementById('docBody');
  if (!docs.length) {
    body.replaceChildren(h('tr', {}, h('td', { colspan: 5 }, emptyState('No documents uploaded yet'))));
    return;
  }
  body.replaceChildren(...docs.map((d) => {
    const actions = h('div', { class: 'btn-group btn-group-sm' },
      h('button', { class: 'btn btn-outline-primary', type: 'button', title: 'Download',
        onclick: () => downloadFile(`/documents/${d.id}/download`, d.originalFilename).catch((e) => toast(e.message, 'danger')) }, icon('download')));
    if (isHr && d.latest && d.verificationStatus !== 'VERIFIED') {
      actions.append(h('button', { class: 'btn btn-outline-success', type: 'button', title: 'Verify', onclick: () => verify(d, 'VERIFIED') }, icon('check2')));
    }
    if (isHr && d.latest && d.verificationStatus !== 'REJECTED') {
      actions.append(h('button', { class: 'btn btn-outline-danger', type: 'button', title: 'Reject', onclick: () => verify(d, 'REJECTED') }, icon('x-lg')));
    }
    return h('tr', { class: d.latest ? '' : 'text-muted' },
      h('td', { text: d.documentLabel }),
      h('td', {}, h('div', { class: 'text-truncate', text: d.originalFilename }),
        h('small', { class: 'text-muted', text: `${fmtSize(d.sizeBytes)}${d.latest ? '' : ' · superseded'}` })),
      h('td', {}, h('div', { class: 'small', text: fmtDateTime(d.uploadedAt) }), h('small', { class: 'text-muted', text: d.uploadedBy })),
      h('td', {}, badge(d.verificationStatus), d.remarks ? h('div', { class: 'small text-muted', text: d.remarks }) : null),
      h('td', { class: 'text-end' }, actions));
  }));
}

async function verify(doc, status) {
  let remarks = null;
  if (status === 'REJECTED') {
    remarks = prompt(`Reason for rejecting "${doc.originalFilename}":`);
    if (!remarks) return;
  }
  try {
    await api(`/documents/${doc.id}/verification`, { method: 'PATCH', body: { status, remarks } });
    toast(status === 'VERIFIED' ? 'Document verified' : 'Document rejected', status === 'VERIFIED' ? 'success' : 'warning');
    loadDocuments();
    loadProgress();
  } catch (err) {
    toast(err.message, 'danger');
  }
}

const MAX_BYTES = 5 * 1024 * 1024;
document.getElementById('uploadForm').addEventListener('submit', async (ev) => {
  ev.preventDefault();
  const form = ev.target;
  const file = form.file.files[0];
  if (!file) return toast('Choose a file first', 'warning');
  if (file.size > MAX_BYTES) return toast('File is larger than 5 MB', 'danger');
  if (!/\.(pdf|png|jpe?g)$/i.test(file.name)) return toast('Only PDF, PNG or JPG files are allowed', 'danger');
  const fd = new FormData();
  fd.append('type', form.type.value);
  fd.append('file', file);
  await withBusy(document.getElementById('uploadBtn'), async () => {
    try {
      await api(`/employees/${id}/documents`, { method: 'POST', form: fd });
      toast('Document uploaded');
      form.reset();
      loadDocuments();
      loadProgress();
    } catch (err) {
      toast(err.message, 'danger');
    }
  });
});

// ------------------------------------------------------------------ history
async function loadHistory() {
  if (!isHr) return;
  const rows = await api(`/employees/${id}/history`);
  const box = document.getElementById('historyBody');
  if (!rows.length) {
    box.replaceChildren(emptyState('No changes recorded'));
    return;
  }
  box.replaceChildren(h('ul', { class: 'list-group list-group-flush small' }, rows.slice(0, 50).map((r) =>
    h('li', { class: 'list-group-item' },
      h('div', { class: 'd-flex justify-content-between' },
        h('strong', { text: r.fieldName ? pretty(r.fieldName.replace(/([A-Z])/g, '_$1')) : pretty(r.action) }),
        h('span', { class: 'text-muted', text: fmtDateTime(r.changedAt) })),
      r.fieldName ? h('div', {}, h('span', { class: 'text-danger text-decoration-line-through', text: r.oldValue ?? '∅' }), ' → ',
        h('span', { class: 'text-success', text: r.newValue ?? '∅' })) : null,
      h('div', { class: 'text-muted', text: `by ${r.changedBy}` })))));
}

loadAll();
