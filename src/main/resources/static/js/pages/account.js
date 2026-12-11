import { api, session } from '../api.js';
import { homeFor, renderShell, requireAuth, showFieldErrors, toast, withBusy } from '../components.js';

const user = requireAuth();
renderShell('Account', '/account.html');

const firstLogin = user.mustChangePassword;
document.getElementById('firstLogin').classList.toggle('d-none', !firstLogin);
const form = document.getElementById('pwForm');

form.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  if (!form.checkValidity()) { form.classList.add('was-validated'); return; }
  await withBusy(document.getElementById('pwSave'), async () => {
    try {
      await api('/auth/change-password', {
        method: 'POST',
        body: { currentPassword: form.currentPassword.value, newPassword: form.newPassword.value },
      });
      session.update({ mustChangePassword: false });
      toast('Password updated');
      form.reset();
      form.classList.remove('was-validated');
      showFieldErrors(form, {});
      if (firstLogin) setTimeout(() => { window.location.href = homeFor(user.role); }, 800);
    } catch (err) {
      form.classList.remove('was-validated');
      showFieldErrors(form, err.fieldErrors);
      toast(err.message, 'danger');
    }
  });
});
