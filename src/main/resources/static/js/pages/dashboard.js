import { api } from '../api.js';
import { badge, barList, emptyState, errorBox, fmtDate, h, loading, progress, renderShell, requireAuth } from '../components.js';

requireAuth(['HR']);
renderShell('Dashboard', '/index.html');

const deptBars = document.getElementById('deptBars');
const typeBars = document.getElementById('typeBars');
const recentBody = document.getElementById('recentBody');

async function load() {
  loading(deptBars);
  loading(typeBars);
  try {
    const d = await api('/dashboard/summary');
    document.getElementById('stTotal').textContent = d.totalEmployees;
    document.getElementById('stActive').textContent = d.activeEmployees;
    document.getElementById('stNew').textContent = d.newlyOnboarded;
    document.getElementById('stPending').textContent = d.pendingOnboarding;
    document.getElementById('stDocs').textContent = d.pendingDocumentVerification;

    deptBars.replaceChildren(d.departmentCounts.length ? barList(d.departmentCounts) : emptyState('No departments yet'));
    typeBars.replaceChildren(barList(d.employmentTypeDistribution));
    document.getElementById('rateBar').replaceChildren(progress(d.onboardingCompletionRate));

    recentBody.replaceChildren(...(d.recentEmployees.length
      ? d.recentEmployees.map((e) => h('tr', {},
        h('td', {}, h('a', { href: `/employee.html?id=${e.id}`, text: e.employeeCode })),
        h('td', { text: e.fullName }),
        h('td', { text: e.departmentName || '—' }),
        h('td', { text: fmtDate(e.dateOfJoining) }),
        h('td', {}, e.onboardingStatus === 'COMPLETED' ? badge('COMPLETED') : progress(e.onboardingPercent))))
      : [h('tr', {}, h('td', { colspan: 5 }, emptyState('No employees registered yet')))]));
  } catch (err) {
    errorBox(deptBars, err);
    typeBars.replaceChildren();
  }
}

load();
