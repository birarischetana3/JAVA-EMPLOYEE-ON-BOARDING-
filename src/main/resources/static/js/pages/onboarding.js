import { api } from '../api.js';
import { emptyState, errorBox, fmtDate, fmtDateTime, h, icon, progress, renderShell, requireAuth } from '../components.js';

const user = requireAuth(['HR', 'MANAGER']);
renderShell('Onboarding', '/onboarding.html');

const pendingBody = document.getElementById('pendingBody');

async function loadPending() {
  pendingBody.replaceChildren(h('tr', {}, h('td', { colspan: 6, class: 'text-center py-4' }, h('div', { class: 'spinner-border text-primary' }))));
  try {
    const rows = await api('/onboarding/pending');
    pendingBody.replaceChildren(...(rows.length ? rows.map((r) => h('tr', {},
      h('td', {}, h('div', { text: r.fullName }), h('small', { class: 'text-muted', text: r.employeeCode })),
      h('td', { text: r.departmentName || '—' }),
      h('td', { text: fmtDate(r.dateOfJoining) }),
      h('td', {}, progress(r.percentComplete)),
      h('td', {}, r.pendingStages.map((s) => h('span', { class: 'badge text-bg-light border me-1 mb-1', text: s }))),
      h('td', { class: 'text-end' }, h('a', { class: 'btn btn-sm btn-outline-primary', href: `/employee.html?id=${r.employeeId}` }, icon('arrow-right')))))
      : [h('tr', {}, h('td', { colspan: 6 }, emptyState('Everyone is fully onboarded')))]));
  } catch (err) {
    pendingBody.replaceChildren(h('tr', {}, h('td', { colspan: 6 }, h('div'))));
    errorBox(pendingBody.querySelector('div'), err);
  }
}

async function loadDocQueue() {
  document.getElementById('docQueueCard').classList.remove('d-none');
  const body = document.getElementById('docQueueBody');
  try {
    const rows = await api('/documents/pending');
    body.replaceChildren(...(rows.length ? rows.map((d) => h('tr', {},
      h('td', {}, h('div', { text: d.employeeName }), h('small', { class: 'text-muted', text: d.employeeCode })),
      h('td', { text: d.documentLabel }),
      h('td', { class: 'text-truncate', text: d.originalFilename }),
      h('td', { text: fmtDateTime(d.uploadedAt) }),
      h('td', { class: 'text-end' }, h('a', { class: 'btn btn-sm btn-outline-primary', href: `/employee.html?id=${d.employeeId}` }, 'Review'))))
      : [h('tr', {}, h('td', { colspan: 5 }, emptyState('No documents waiting')))]));
  } catch (err) {
    body.replaceChildren(h('tr', {}, h('td', { colspan: 5 }, h('div'))));
    errorBox(body.querySelector('div'), err);
  }
}

loadPending();
if (user.role === 'HR') loadDocQueue();
