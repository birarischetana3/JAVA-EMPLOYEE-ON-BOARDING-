import { api, session } from '../api.js';
import { h, homeFor, withBusy } from '../components.js';

if (session.isValid()) {
  window.location.href = homeFor(session.user.role);
}

const alertBox = document.getElementById('loginAlert');
const params = new URLSearchParams(location.search);
if (params.has('expired')) {
  alertBox.replaceChildren(h('div', { class: 'alert alert-warning py-2', text: 'Your session expired. Please sign in again.' }));
}

document.getElementById('loginForm').addEventListener('submit', async (ev) => {
  ev.preventDefault();
  const form = ev.target;
  if (!form.checkValidity()) {
    form.classList.add('was-validated');
    return;
  }
  await withBusy(document.getElementById('loginBtn'), async () => {
    try {
      const res = await api('/auth/login', {
        method: 'POST',
        body: { email: form.email.value.trim(), password: form.password.value },
      });
      session.save(res);
      window.location.href = res.mustChangePassword ? '/account.html?first=1' : homeFor(res.role);
    } catch (err) {
      alertBox.replaceChildren(h('div', { class: 'alert alert-danger py-2', text: err.message }));
      form.password.value = '';
    }
  });
});
