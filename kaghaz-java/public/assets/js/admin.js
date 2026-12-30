/* Kaghaz DMS - administration: analytics, users, documents, taxonomy, settings, audit, backups, eDiscovery. */
(function () {
  'use strict';

  const K = window.K;
  const Admin = {};
  window.Admin = Admin;

  const fmt = K.fmtBytes;

  Admin.engineBadge = function (ok, label) {
    return '<span class="engine-pill ' + (ok ? 'ok' : 'off') + '"><span class="engine-dot"></span>' + K.esc(label) + '</span>';
  };

  Admin.driverBanner = function (system) {
    if (system.data_driver === 'deta') {
      return '<div class="alert alert-success">' + K.icon('database') + '<div><strong>Deta Base-compatible API connected.</strong> Collections are read from and written to the endpoint in <code>DETA_BASE_URL</code>. Uploaded files stay encrypted on this server\'s disk.</div></div>';
    }
    return '';
  };

  Admin.cloneChartsNote = function () { /* charts are destroyed by App.renderRoute */ };

  // ---------------------------------------------------------------------
  // Overview
  // ---------------------------------------------------------------------
  Admin.renderOverview = async function (page) {
    page.innerHTML = '<div class="route-loading">' + K.skeleton(6) + '</div>';
    let res;
    try { res = await K.api('/admin/overview'); } catch (err) { page.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load analytics', err.message) + '</div>'; return; }
    if (App.route.path !== '/admin/overview') return;
    const data = res.data, t = data.totals, c = data.charts, sys = res.data.system;
    const pct = t.storage_limit > 0 ? Math.min(100, Math.round((t.storage_used / t.storage_limit) * 100)) : 0;
    const nf = new Intl.NumberFormat(K.locale());
    const money = (value, currency) => { try { return new Intl.NumberFormat(K.locale(), { style: 'currency', currency: currency || 'USD', maximumFractionDigits: 2 }).format(Number(value) || 0); } catch (e) { return (currency || 'USD') + ' ' + Number(value).toFixed(2); } };

    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">Administration</p><h1 class="page-title">System overview</h1><p class="page-sub">Users, documents, storage, approvals, and activity across the whole workspace.</p></div>' +
      '<div class="page-actions"><a class="btn btn-secondary" href="#/admin/audit">' + K.icon('activity') + 'Audit log</a><a class="btn btn-primary" href="#/admin/users">' + K.icon('users') + 'Manage users</a></div></div>' +
      Admin.driverBanner(sys) +
      '<div class="kpi-grid">' +
        '<a class="kpi-card" href="#/admin/users"><span class="kpi-icon tone-green">' + K.icon('users') + '</span><p class="kpi-label">Total users</p><p class="kpi-value">' + nf.format(t.users) + '</p><p class="kpi-note">' + t.active_users + ' active · ' + t.admins + ' admin · ' + t.staff + ' staff</p></a>' +
        '<a class="kpi-card" href="#/admin/documents"><span class="kpi-icon tone-blue">' + K.icon('files') + '</span><p class="kpi-label">Documents</p><p class="kpi-value">' + nf.format(t.docs) + '</p><p class="kpi-note">' + t.archived + ' archived · ' + t.trash + ' in trash</p></a>' +
        '<a class="kpi-card' + (t.pending_approvals > 0 ? ' kpi-attention' : '') + '" href="#/admin/documents?status=review"><span class="kpi-icon tone-amber">' + K.icon('clock') + '</span><p class="kpi-label">Pending approvals</p><p class="kpi-value">' + nf.format(t.pending_approvals) + '</p><p class="kpi-note">' + (t.pending_approvals > 0 ? 'Waiting for staff or admin review' : 'Nothing is waiting for review') + '</p></a>' +
        '<div class="kpi-card kpi-static"><span class="kpi-icon tone-plum">' + K.icon('harddrive') + '</span><p class="kpi-label">Storage used</p><p class="kpi-value">' + fmt(t.storage_used) + '</p><div class="progress"><span style="width:' + pct + '%"></span></div><p class="kpi-note">' + pct + '% of ' + fmt(t.storage_limit) + ' allocated · ' + nf.format(t.storage_files) + ' encrypted file(s)</p></div>' +
        '<div class="kpi-card kpi-static"><span class="kpi-icon tone-teal">' + K.icon('upload') + '</span><p class="kpi-label">Uploads today</p><p class="kpi-value">' + nf.format(t.uploads_today) + '</p><p class="kpi-note">Across all users (UTC day)</p></div>' +
        '<div class="kpi-card kpi-static"><span class="kpi-icon tone-rose">' + K.icon('chart') + '</span><p class="kpi-label">Est. storage cost / month</p><p class="kpi-value kpi-value-sm">' + K.esc(money(t.storage_cost_month, t.currency)) + '</p><p class="kpi-note">Based on the rate set in Settings</p></div>' +
      '</div>' +
      '<div class="admin-charts-grid">' +
        '<section class="card chart-card span-2"><div class="card-head"><div><h2>Uploads per day</h2><p>New documents created over the last 14 days (all users).</p></div><span class="card-chip">' + nf.format(c.uploads_by_day.values.reduce((a, b) => a + b, 0)) + ' in 14 days</span></div><div class="card-body"><div class="chart-box"><canvas id="chart-uploads" role="img" aria-label="Uploads per day for the last 14 days"></canvas></div></div></section>' +
        '<section class="card chart-card"><div class="card-head"><div><h2>Documents by category</h2><p>Active, non-trashed documents.</p></div></div><div class="card-body"><div class="chart-box"><canvas id="chart-category" role="img" aria-label="Documents by category"></canvas></div></div></section>' +
        '<section class="card chart-card"><div class="card-head"><div><h2>Workflow status</h2><p>Where active documents sit in the approval flow.</p></div></div><div class="card-body"><div class="chart-box"><canvas id="chart-status" role="img" aria-label="Documents by workflow status"></canvas></div></div></section>' +
        '<section class="card chart-card"><div class="card-head"><div><h2>Storage by user</h2><p>Top six owners by encrypted storage used.</p></div></div><div class="card-body"><div class="chart-box"><canvas id="chart-storage" role="img" aria-label="Storage used by user"></canvas></div></div></section>' +
        '<section class="card chart-card"><div class="card-head"><div><h2>Recent activity</h2><p>Latest entries in the tamper-evident audit chain.</p></div><a class="btn btn-ghost btn-sm" href="#/admin/audit">View all ' + K.icon('arrowRight') + '</a></div><div class="card-body"><div class="activity-list activity-scroll">' + (data.recent_activity.length ? data.recent_activity.map((log) => Docs.auditLine(log)).join('') : '<div class="inline-empty"><p>No activity yet.</p></div>') + '</div></div></section>' +
      '</div>' +
      '<div class="system-strip card card-pad">' +
        '<div class="system-strip-main"><h3>' + K.icon('settings') + 'Runtime checks</h3><div class="engine-row">' +
          Admin.engineBadge(!!sys.engines.clamav, sys.engines.clamav ? 'ClamAV malware scan active' : 'ClamAV not installed - basic signature scan') +
          Admin.engineBadge(!!sys.engines.tesseract, sys.engines.tesseract ? 'Tesseract OCR active' : 'Tesseract OCR not installed') +
          Admin.engineBadge(!!sys.engines.pdftotext, sys.engines.pdftotext ? 'pdftotext active' : 'pdftotext not installed - built-in PDF text fallback') +
          Admin.engineBadge(sys.deta_configured, sys.deta_configured ? 'Deta Base keys configured' : 'Deta Base keys not configured') +
        '</div><p class="system-note">Driver: <strong>' + K.esc(sys.data_driver === 'deta' ? 'Deta Base-compatible API' : 'local JSON files') + '</strong> · Backups: <strong>' + sys.backup_count + '</strong>' + (sys.latest_backup ? ' (latest ' + K.esc(K.timeAgo(sys.latest_backup.created_at)) + ', ' + fmt(sys.latest_backup.size) + ')' : '') + '</p></div>' +
        '<div class="system-strip-actions"><a class="btn btn-secondary btn-sm" href="#/admin/backups">' + K.icon('database') + 'Backups</a><a class="btn btn-secondary btn-sm" href="#/admin/settings">' + K.icon('settings') + 'Settings</a></div>' +
      '</div>';

    const labelDates = c.uploads_by_day.labels.map((d) => K.fmtDate(d + 'T12:00:00Z', 'short'));
    if (c.uploads_by_day.values.some((v) => v > 0)) {
      App.chart('chart-uploads', {
        type: 'line',
        data: { labels: labelDates, datasets: [{ label: 'Uploads', data: c.uploads_by_day.values, borderColor: '#818cf8', backgroundColor: 'rgba(129, 140, 248, 0.18)', fill: true, tension: 0.35, borderWidth: 2.5, pointRadius: 3.5, pointBackgroundColor: '#4f46e5', pointBorderColor: '#fffdf8', pointBorderWidth: 2 }] },
        options: { plugins: { legend: { display: false }, tooltip: { backgroundColor: '#0f172a', padding: 10, displayColors: false } }, scales: { x: { grid: { display: false }, border: { display: false } }, y: { beginAtZero: true, ticks: { precision: 0, stepSize: 1 }, grid: App.chartGrid(), border: { display: false } } } }
      });
    } else { Admin.chartFallback('chart-uploads', 'No uploads in the last 14 days.'); }

    const catTotal = c.by_category.values.reduce((a, b) => a + b, 0);
    if (catTotal > 0) {
      App.chart('chart-category', {
        type: 'doughnut',
        data: { labels: c.by_category.labels, datasets: [{ data: c.by_category.values, backgroundColor: c.by_category.colors, borderColor: '#0f172a', borderWidth: 3, hoverOffset: 4 }] },
        options: { cutout: '64%', plugins: { legend: { position: 'bottom', labels: { boxWidth: 10, boxHeight: 10, usePointStyle: true, pointStyle: 'circle', padding: 12, font: { size: 11 } } }, tooltip: { backgroundColor: '#0f172a', padding: 10 } } }
      });
    } else { Admin.chartFallback('chart-category', 'No categorized documents yet.'); }

    if (c.by_status.values.some((v) => v > 0)) {
      App.chart('chart-status', {
        type: 'bar',
        data: { labels: c.by_status.labels, datasets: [{ label: 'Documents', data: c.by_status.values, backgroundColor: ['#94a3b8', '#fbbf24', '#818cf8', '#2dd4bf', '#f87171'], borderRadius: 6, barThickness: 22 }] },
        options: { indexAxis: 'y', plugins: { legend: { display: false }, tooltip: { backgroundColor: '#0f172a', padding: 10, displayColors: false } }, scales: { x: { beginAtZero: true, ticks: { precision: 0, stepSize: 1 }, grid: App.chartGrid(), border: { display: false } }, y: { grid: { display: false }, border: { display: false } } } }
      });
    } else { Admin.chartFallback('chart-status', 'No active documents yet.'); }

    if (c.storage_by_user.values.some((v) => v > 0)) {
      App.chart('chart-storage', {
        type: 'bar',
        data: { labels: c.storage_by_user.labels, datasets: [{ label: 'Storage', data: c.storage_by_user.values, backgroundColor: c.storage_by_user.colors, borderRadius: 6, barThickness: 20 }] },
        options: { indexAxis: 'y', plugins: { legend: { display: false }, tooltip: { backgroundColor: '#0f172a', padding: 10, displayColors: false, callbacks: { label: (ctx) => ' ' + fmt(ctx.raw) } } }, scales: { x: { beginAtZero: true, ticks: { callback: (v) => fmt(v) }, grid: App.chartGrid(), border: { display: false } }, y: { grid: { display: false }, border: { display: false } } } }
      });
    } else { Admin.chartFallback('chart-storage', 'No storage used yet.'); }
  };

  Admin.chartFallback = function (canvasId, text) {
    const canvas = document.getElementById(canvasId);
    if (canvas && canvas.parentElement) canvas.parentElement.innerHTML = '<div class="chart-fallback">' + K.esc(text) + '</div>';
  };

  // ---------------------------------------------------------------------
  // Users
  // ---------------------------------------------------------------------
  Admin.renderUsers = async function (page, query) {
    const filters = { q: query.q || '', role: query.role || '', status: query.status || '' };
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">Administration</p><h1 class="page-title">User accounts</h1><p class="page-sub">Add people, assign roles, block access, set storage limits, or delete accounts.</p></div><div class="page-actions"><button type="button" class="btn btn-primary" id="admin-add-user">' + K.icon('plus') + 'Add user</button></div></div>' +
      '<form class="card filter-card" id="user-filters"><div class="filters-grid">' +
        '<div class="field"><label for="uf-q">Search</label><input id="uf-q" name="q" type="search" value="' + K.esc(filters.q) + '" placeholder="Name or email"></div>' +
        '<div class="field"><label for="uf-role">Role</label><select id="uf-role" name="role"><option value="">All roles</option>' + ['admin', 'staff', 'user'].map((r) => '<option value="' + r + '"' + (filters.role === r ? ' selected' : '') + '>' + r.charAt(0).toUpperCase() + r.slice(1) + '</option>').join('') + '</select></div>' +
        '<div class="field"><label for="uf-status">Status</label><select id="uf-status" name="status"><option value="">All statuses</option><option value="active"' + (filters.status === 'active' ? ' selected' : '') + '>Active</option><option value="blocked"' + (filters.status === 'blocked' ? ' selected' : '') + '>Blocked</option></select></div>' +
        '<div class="field field-actions"><button type="submit" class="btn btn-primary">' + K.icon('filter') + 'Apply</button><button type="button" class="btn btn-ghost" id="uf-clear">Clear</button></div>' +
      '</div></form><div id="users-results">' + K.skeleton(5) + '</div>';

    const results = page.querySelector('#users-results');
    const form = page.querySelector('#user-filters');
    let state = { query: Object.assign({}, filters), page: 1, items: [] };

    const syncUrl = () => { const qs = K.query(state.query); history.replaceState(null, '', location.pathname + '#/admin/users' + (qs ? '?' + qs : '')); };
    const load = async () => {
      results.innerHTML = K.skeleton(5);
      let res;
      try { res = await K.api('/admin/users?' + K.query(state.query)); } catch (err) { results.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load users', err.message) + '</div>'; return; }
      state.items = res.items;
      if (!res.items.length) { results.innerHTML = '<div class="card">' + K.empty('users', 'No users match these filters', 'Try another search, or clear the filters.') + '</div>'; return; }
      results.innerHTML = '<div class="list-summary"><span><strong>' + res.total + '</strong> user account' + (res.total === 1 ? '' : 's') + '</span></div>' +
        '<div class="card table-card"><div class="table-wrap"><table class="data-table"><thead><tr><th>User</th><th>Role</th><th>Status</th><th>Storage</th><th>Docs</th><th>Joined</th><th class="th-actions">Actions</th></tr></thead><tbody>' +
        res.items.map((u) => {
          const self = u.id === App.user.id;
          const pct = u.storage_limit_bytes > 0 ? Math.min(100, Math.round((u.storage_used / u.storage_limit_bytes) * 100)) : 0;
          const storageTone = pct >= 90 ? ' progress-danger' : pct >= 70 ? ' progress-warn' : '';
          return '<tr data-user-id="' + K.esc(u.id) + '">' +
            '<td><div class="table-user">' + K.avatar(u.name, u.avatar_color, 'sm') + '<div><strong>' + K.esc(u.name) + (self ? ' <span class="you-tag">You</span>' : '') + '</strong><span>' + K.esc(u.email) + '</span></div></div></td>' +
            '<td>' + K.rolePill(u.role) + '</td>' +
            '<td><span class="pill ' + (u.status === 'active' ? 'pill-approved' : 'pill-rejected') + '"><span class="pill-dot"></span>' + (u.status === 'active' ? 'Active' : 'Blocked') + '</span></td>' +
            '<td><div class="storage-cell"><div class="progress progress-sm' + storageTone + '"><span style="width:' + pct + '%"></span></div><span>' + fmt(u.storage_used) + ' / ' + fmt(u.storage_limit_bytes) + '</span></div></td>' +
            '<td>' + Number(u.docs_count || 0) + '</td>' +
            '<td class="nowrap">' + K.esc(K.fmtDate(u.created_at, 'date')) + '</td>' +
            '<td><div class="row-actions"><button type="button" class="icon-btn" data-uaction="edit" title="Edit user" aria-label="Edit ' + K.esc(u.name) + '">' + K.icon('edit') + '</button>' +
              (self ? '' : '<button type="button" class="icon-btn' + (u.status === 'active' ? '' : ' icon-btn-accent') + '" data-uaction="toggle" title="' + (u.status === 'active' ? 'Block user' : 'Unblock user') + '" aria-label="' + (u.status === 'active' ? 'Block ' : 'Unblock ') + K.esc(u.name) + '">' + K.icon(u.status === 'active' ? 'lock' : 'unlock') + '</button><button type="button" class="icon-btn icon-btn-danger" data-uaction="delete" title="Delete user" aria-label="Delete ' + K.esc(u.name) + '">' + K.icon('trash') + '</button>') +
            '</div></td></tr>';
        }).join('') + '</tbody></table></div></div>';
    };

    form.addEventListener('submit', (e) => {
      e.preventDefault();
      state.query = { q: form.elements.q.value.trim(), role: form.elements.role.value, status: form.elements.status.value };
      syncUrl(); load();
    });
    page.querySelector('#uf-clear').addEventListener('click', () => { form.reset(); state.query = { q: '', role: '', status: '' }; syncUrl(); load(); });
    page.querySelector('#admin-add-user').addEventListener('click', () => Admin.openUserModal(null, load));

    results.addEventListener('click', async (e) => {
      const btn = e.target.closest('[data-uaction]');
      if (!btn) return;
      const row = btn.closest('[data-user-id]');
      const user = state.items.find((u) => u.id === row.dataset.userId);
      if (!user) return;
      if (btn.dataset.uaction === 'edit') { Admin.openUserModal(user, load); return; }
      if (btn.dataset.uaction === 'toggle') {
        const blocking = user.status === 'active';
        if (!(await K.confirm({ title: blocking ? 'Block this user?' : 'Unblock this user?', message: blocking ? '"' + user.name + '" will be signed out and cannot sign in again until unblocked. Their documents stay in place.' : '"' + user.name + '" can sign in again and keep their current role and documents.', confirmLabel: blocking ? 'Block user' : 'Unblock user', danger: blocking }))) return;
        try {
          await K.api('/admin/users/' + user.id, { method: 'PUT', body: { status: blocking ? 'blocked' : 'active' } });
          K.toast(blocking ? 'User blocked and signed out.' : 'User unblocked.'); await load();
        } catch (err) { K.toast(err.message, 'error'); }
        return;
      }
      if (btn.dataset.uaction === 'delete') {
        if (!(await K.confirm({ title: 'Delete this user?', message: '"' + user.name + '" (' + user.email + ') will be permanently removed, together with ' + user.docs_count + ' document(s) they own and all their versions. This cannot be undone.\nUsers who own documents under legal hold cannot be deleted.', confirmLabel: 'Delete user and documents', danger: true }))) return;
        try { const res = await K.api('/admin/users/' + user.id, { method: 'DELETE' }); K.toast(res.message || 'User deleted.'); await load(); await App.refreshMeta(true); }
        catch (err) { K.toast(err.message, 'error'); }
      }
    });
    Admin.activeReload = load;
    await load();
  };

  Admin.openUserModal = function (user, onSaved) {
    const editing = !!user;
    const body =
      '<form id="admin-user-form" class="form-grid" novalidate>' +
        '<div class="form-grid two"><div class="field"><label for="au-name">Full name</label><input id="au-name" name="name" type="text" maxlength="80" required autofocus value="' + K.esc(editing ? user.name : '') + '"></div>' +
        '<div class="field"><label for="au-email">Email address</label><input id="au-email" name="email" type="email" required value="' + K.esc(editing ? user.email : '') + '" autocomplete="off"></div></div>' +
        (editing ? '' : '<div class="field"><label for="au-password">Temporary password</label><input id="au-password" name="password" type="password" required autocomplete="new-password" placeholder="8+ characters with a letter and a number"><span class="field-hint">Share it securely. The user can change it from Profile &amp; security.</span></div>') +
        '<div class="form-grid two"><div class="field"><label for="au-role">Role</label><select id="au-role" name="role"><option value="user"' + (editing && user.role === 'user' ? ' selected' : '') + '>User - own documents and shared files</option><option value="staff"' + (editing && user.role === 'staff' ? ' selected' : '') + '>Staff - view all, approve, publish</option><option value="admin"' + (editing && user.role === 'admin' ? ' selected' : '') + '>Admin - full system access</option></select><span class="field-hint">Only admins see this dashboard. Staff review and approve documents.</span></div>' +
        '<div class="field"><label for="au-status">Account status</label><select id="au-status" name="status"><option value="active"' + (!editing || user.status === 'active' ? ' selected' : '') + '>Active</option><option value="blocked"' + (editing && user.status === 'blocked' ? ' selected' : '') + '>Blocked</option></select></div></div>' +
        '<div class="field"><label for="au-limit">Storage limit (MB)</label><input id="au-limit" name="storage_limit_mb" type="number" min="1" max="10485760" required value="' + K.esc(editing ? user.storage_limit_mb : ((App.settings && App.settings.storage_limit_mb) || 102400)) + '"><span class="field-hint">102400 MB = 100 GB. Uploads count every version ever stored. Existing files above a new lower limit stay readable, but new uploads are blocked until usage drops.</span></div>' +
        '<div class="form-error-box" hidden></div>' +
        (editing && user.totp_enabled ? '<label class="check-label"><input type="checkbox" name="reset_totp"><span>Reset authenticator app (the user lost their phone). They get email codes again.</span></label>' : '') +
        '<div class="modal-actions"><button type="button" class="btn btn-secondary" data-user-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-primary">' + K.icon('check') + (editing ? 'Save user' : 'Create user') + '</button></div>' +
      '</form>';
    const modal = K.modal({ title: editing ? 'Edit user' : 'Add user', subtitle: editing ? user.email : 'Create an account and share the temporary password securely.', size: 'lg', body });
    const form = modal.body.querySelector('#admin-user-form');
    modal.body.querySelector('[data-user-cancel]').addEventListener('click', modal.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const payload = { name: form.elements.name.value.trim(), email: form.elements.email.value.trim(), role: form.elements.role.value, status: form.elements.status.value, storage_limit_mb: Number(form.elements.storage_limit_mb.value) };
      if (!editing) payload.password = form.elements.password.value;
      if (form.elements.reset_totp && form.elements.reset_totp.checked) payload.reset_totp = true;
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true;
        if (editing) await K.api('/admin/users/' + user.id, { method: 'PUT', body: payload });
        else await K.api('/admin/users', { method: 'POST', body: payload });
        modal.close(); K.toast(editing ? 'User updated.' : 'User account created.'); if (typeof onSaved === 'function') onSaved();
      } catch (err) { const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; errBox.hidden = false; errBox.innerHTML = K.formError(err.message); }
    });
  };

  // ---------------------------------------------------------------------
  // All documents
  // ---------------------------------------------------------------------
  Admin.renderDocuments = async function (page, query) {
    const view = query.view === 'trash' ? 'trash' : 'active';
    const filters = { q: query.q || '', status: query.status || '', category: query.category || '', owner: query.owner || '' };
    let meta;
    try { meta = await App.refreshMeta(true); } catch (err) { page.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load', err.message) + '</div>'; return; }
    const cats = meta.categories || [];
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">Administration</p><h1 class="page-title">All documents</h1><p class="page-sub">Review, approve, publish, trash, restore, and permanently delete any document in the workspace.</p></div>' +
      '<div class="page-actions"><a class="btn btn-secondary" href="#/admin/ediscovery">' + K.icon('scale') + 'eDiscovery search</a></div></div>' +
      '<div class="seg-tabs" role="tablist" aria-label="Document view"><a class="seg-tab' + (view === 'active' ? ' active' : '') + '" href="#/admin/documents" role="tab" aria-selected="' + (view === 'active') + '">' + K.icon('files') + 'Active documents</a><a class="seg-tab' + (view === 'trash' ? ' active' : '') + '" href="#/admin/documents?view=trash" role="tab" aria-selected="' + (view === 'trash') + '">' + K.icon('trash') + 'Trash</a></div>' +
      (view === 'trash' ? '<div class="alert alert-info">' + K.icon('info') + '<div>Trash shows deleted documents from every user. Restore returns a document to its owner. Delete forever removes all encrypted versions and cannot be undone; legal holds block both the move to trash and permanent deletion.</div></div>' : '') +
      '<form class="card filter-card" id="admin-doc-filters"><div class="filters-grid">' +
        '<div class="field"><label for="adf-q">Search</label><input id="adf-q" name="q" type="search" value="' + K.esc(filters.q) + '" placeholder="Title, tag, or text inside a document"></div>' +
        '<div class="field"><label for="adf-status">Status</label><select id="adf-status" name="status"><option value="">All statuses</option>' + ['draft', 'review', 'approved', 'published', 'rejected'].map((s) => '<option value="' + s + '"' + (filters.status === s ? ' selected' : '') + '>' + K.statusMeta(s).label + '</option>').join('') + '</select></div>' +
        '<div class="field"><label for="adf-category">Category</label><select id="adf-category" name="category"><option value="">All categories</option>' + cats.map((c) => '<option value="' + K.esc(c.id) + '"' + (filters.category === c.id ? ' selected' : '') + '>' + K.esc(c.name) + '</option>').join('') + '</select></div>' +
        '<div class="field"><label for="adf-owner">Owner</label><input id="adf-owner" name="owner" type="search" value="' + K.esc(filters.owner) + '" placeholder="Name or email"></div>' +
        '<div class="field field-actions"><button type="submit" class="btn btn-primary">' + K.icon('filter') + 'Apply</button><button type="button" class="btn btn-ghost" id="adf-clear">Clear</button></div>' +
      '</div></form><div id="admin-docs-results">' + K.skeleton(5) + '</div>';

    const results = page.querySelector('#admin-docs-results');
    const form = page.querySelector('#admin-doc-filters');
    let state = { view, filters: Object.assign({}, filters), page: Number(query.page) || 1, items: [], data: null };

    const syncUrl = () => {
      const params = Object.assign({}, state.filters);
      if (state.view === 'trash') params.view = 'trash';
      if (state.page > 1) params.page = String(state.page);
      const qs = K.query(params);
      history.replaceState(null, '', location.pathname + '#/admin/documents' + (qs ? '?' + qs : ''));
    };

    const load = async (pageNum) => {
      state.page = Math.max(1, Number(pageNum) || 1);
      results.innerHTML = K.skeleton(5);
      const params = Object.assign({}, state.filters, {
        scope: state.view === 'trash' ? 'trash' : 'all', page: state.page, per_page: 20, include_archived: '1', sort: 'updated', order: 'desc'
      });
      let res;
      try { res = await K.api('/documents?' + K.query(params)); } catch (err) { results.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load documents', err.message) + '</div>'; return; }
      state.data = res; state.items = res.items;
      render();
    };

    const canBulkDelete = (doc) => {
      const perms = doc.permissions || {};
      if (doc.legal_hold) return false;
      return state.view === 'trash' ? !!perms.can_force_delete : !!perms.can_delete;
    };
    const boxes = () => Array.from(results.querySelectorAll('[data-select]'));
    const syncSelection = () => {
      const list = boxes();
      const count = list.filter((b) => b.checked).length;
      const all = results.querySelector('[data-select-all]');
      if (!all) return;
      all.checked = count > 0 && count === list.length;
      all.indeterminate = count > 0 && count < list.length;
      results.querySelector('[data-bulk-count]').textContent = count + ' selected';
      results.querySelector('[data-bulk-delete]').disabled = !count;
    };
    const bulkDelete = async (button) => {
      const ids = boxes().filter((b) => b.checked).map((b) => b.closest('[data-doc-id]').dataset.docId);
      if (!ids.length) return;
      const forever = state.view === 'trash';
      const label = ids.length + ' document' + (ids.length === 1 ? '' : 's');
      if (!(await K.confirm({ title: forever ? 'Delete ' + label + ' forever?' : 'Move ' + label + ' to trash?', message: forever ? 'All encrypted versions, shares, and comments are removed. This cannot be undone.' : 'The owners or an admin can restore them later.', confirmLabel: forever ? 'Delete forever' : 'Move to trash', danger: true }))) return;
      button.disabled = true;
      let done = 0;
      const errors = [];
      for (const id of ids) {
        try {
          if (forever) await K.api('/documents/' + id + '/force', { method: 'DELETE' });
          else await K.api('/documents/' + id, { method: 'DELETE', body: { reason: 'Bulk delete by admin' } });
          done += 1;
        } catch (err) { errors.push(err.message); }
      }
      if (errors.length) K.toast(done + ' deleted, ' + errors.length + ' failed: ' + errors[0], 'error');
      else K.toast(done + (forever ? ' permanently deleted.' : ' moved to trash.'));
      await load(state.page);
      if (state.data && !state.data.items.length && state.page > 1) await load(state.data.pages || 1);
      App.softRefresh();
    };
    results.addEventListener('change', (e) => {
      if (e.target.matches('[data-select-all]')) boxes().forEach((b) => { b.checked = e.target.checked; });
      if (e.target.matches('[data-select-all], [data-select]')) syncSelection();
    });

    const render = () => {
      const res = state.data;
      if (!res.items.length) {
        results.innerHTML = '<div class="card">' + K.empty(state.view === 'trash' ? 'trash' : 'files', state.view === 'trash' ? 'Trash is empty' : 'No documents match these filters', state.view === 'trash' ? 'Deleted documents will appear here.' : 'Try clearing one or more filters.') + '</div>';
        return;
      }
      const start = (res.page - 1) * res.per_page + 1;
      const end = Math.min(res.total, start + res.items.length - 1);
      const rows = res.items.map((doc) => {
        const perms = doc.permissions || {};
        const badges = [];
        if (doc.archived_at) badges.push('<span class="mini-badge"><span class="mini-badge-icon">' + K.icon('archive') + '</span>Archived</span>');
        if (doc.legal_hold) badges.push('<span class="mini-badge hold"><span class="mini-badge-icon">' + K.icon('lock') + '</span>Legal hold</span>');
        if (doc.esign) badges.push('<span class="mini-badge signed"><span class="mini-badge-icon">' + K.icon('check') + '</span>Signed</span>');
        let actions = '<button type="button" class="icon-btn" data-daction="view" title="Open document" aria-label="Open ' + K.esc(doc.title) + '">' + K.icon('eye') + '</button>';
        if (state.view === 'active') {
          if (doc.status === 'review' && perms.can_approve) {
            actions += '<button type="button" class="btn btn-primary btn-xs" data-daction="approve">' + K.icon('check') + 'Approve</button><button type="button" class="btn btn-danger-ghost btn-xs" data-daction="reject">' + K.icon('x') + 'Reject</button>';
          }
          if (doc.status === 'approved' && perms.can_publish) actions += '<button type="button" class="btn btn-secondary btn-xs" data-daction="publish">' + K.icon('globe') + 'Publish</button>';
          if (perms.can_delete) actions += '<button type="button" class="icon-btn icon-btn-danger" data-daction="delete" title="' + (doc.legal_hold ? 'Legal hold blocks deletion' : 'Move to trash') + '" aria-label="Move ' + K.esc(doc.title) + ' to trash"' + (doc.legal_hold ? ' disabled' : '') + '>' + K.icon('trash') + '</button>';
        } else {
          if (perms.can_restore) actions += '<button type="button" class="btn btn-secondary btn-xs" data-daction="restore">' + K.icon('restore') + 'Restore</button>';
          actions += '<button type="button" class="icon-btn icon-btn-danger" data-daction="force" title="' + (doc.legal_hold ? 'Legal hold blocks permanent deletion' : 'Delete forever') + '" aria-label="Delete ' + K.esc(doc.title) + ' forever"' + (doc.legal_hold ? ' disabled' : '') + '>' + K.icon('trash') + '</button>';
        }
        const check = canBulkDelete(doc) ? '<input type="checkbox" class="doc-check" data-select aria-label="Select ' + K.esc(doc.title) + '">' : '<span class="doc-check" aria-hidden="true"></span>';
        return '<tr data-doc-id="' + K.esc(doc.id) + '">' +
          '<td><div class="table-doc">' + check + Docs.glyph(doc.extension, true) + '<div><strong>' + K.esc(doc.title) + '</strong><span>' + K.esc(doc.owner_name) + ' · ' + K.esc(doc.original_name) + ' · ' + fmt(doc.size) + '</span></div></div></td>' +
          '<td>' + Docs.categoryChip(doc) + '</td>' +
          '<td><span class="pill-row">' + K.statusPill(doc.status) + badges.join('') + '</span></td>' +
          '<td class="nowrap">v' + doc.current_version + ' · ' + fmt(doc.total_size) + '</td>' +
          '<td class="nowrap">' + (doc.deleted_at ? 'Deleted ' + K.esc(K.timeAgo(doc.deleted_at)) : K.esc(K.timeAgo(doc.updated_at))) + '</td>' +
          '<td><div class="row-actions">' + actions + '</div></td></tr>';
      }).join('');
      const pager = res.pages > 1 ? '<div class="pagination"><button type="button" class="btn btn-secondary btn-sm" data-page="' + (res.page - 1) + '"' + (res.page <= 1 ? ' disabled' : '') + '>' + K.icon('chevronLeft') + 'Previous</button><span>Page <strong>' + res.page + '</strong> of ' + res.pages + '</span><button type="button" class="btn btn-secondary btn-sm" data-page="' + (res.page + 1) + '"' + (res.page >= res.pages ? ' disabled' : '') + '>Next' + K.icon('chevronRight') + '</button></div>' : '';
      results.innerHTML = '<div class="list-summary"><span>Showing <strong>' + start + '-' + end + '</strong> of <strong>' + res.total + '</strong></span><span class="list-summary-note">' + (state.view === 'trash' ? 'Restore returns a document to its owner.' : 'Approve or reject documents that are in review.') + '</span></div>' +
        '<div class="card bulk-bar"><label class="check-label"><input type="checkbox" data-select-all><span>Select all on this page</span></label><span class="bulk-count" data-bulk-count>0 selected</span><button type="button" class="btn btn-danger-ghost btn-sm" data-bulk-delete disabled>' + K.icon('trash') + (state.view === 'trash' ? 'Delete selected forever' : 'Delete selected') + '</button></div>' +
        '<div class="card table-card"><div class="table-wrap"><table class="data-table"><thead><tr><th>Document</th><th>Category</th><th>Status</th><th>Size</th><th>' + (state.view === 'trash' ? 'Deleted' : 'Updated') + '</th><th class="th-actions">Actions</th></tr></thead><tbody>' + rows + '</tbody></table></div></div>' + pager;
    };

    const readForm = () => {
      const fd = new FormData(form);
      state.filters = { q: String(fd.get('q') || '').trim(), status: String(fd.get('status') || ''), category: String(fd.get('category') || ''), owner: String(fd.get('owner') || '').trim() };
      state.page = 1;
    };
    form.addEventListener('submit', (e) => { e.preventDefault(); readForm(); syncUrl(); load(1); });
    page.querySelector('#adf-clear').addEventListener('click', () => { form.reset(); readForm(); syncUrl(); load(1); });

    results.addEventListener('click', async (e) => {
      const pageBtn = e.target.closest('[data-page]');
      if (pageBtn) { if (!pageBtn.disabled) { await load(Number(pageBtn.dataset.page)); syncUrl(); } return; }
      const bulkBtn = e.target.closest('[data-bulk-delete]');
      if (bulkBtn) { await bulkDelete(bulkBtn); return; }
      const btn = e.target.closest('[data-daction]');
      if (!btn || btn.disabled) return;
      const row = btn.closest('[data-doc-id]');
      const doc = state.items.find((d) => d.id === row.dataset.docId);
      if (!doc) return;
      const action = btn.dataset.daction;
      if (action === 'view') { Docs.openDetail(doc.id); return; }
      try {
        if (action === 'approve' || action === 'publish') {
          btn.disabled = true;
          const res = await K.api('/documents/' + doc.id + '/workflow', { method: 'POST', body: { action } });
          K.toast(res.message || 'Workflow updated.'); await load(state.page); App.softRefresh();
        } else if (action === 'reject') {
          Admin.rejectDialog(doc, async () => { await load(state.page); App.softRefresh(); });
        } else if (action === 'delete') {
          if (!(await K.confirm({ title: 'Move to trash?', message: 'Move "' + doc.title + '" (owned by ' + doc.owner_name + ') to trash? The owner or an admin can restore it later.', confirmLabel: 'Move to trash', danger: true }))) return;
          const res = await K.api('/documents/' + doc.id, { method: 'DELETE', body: { reason: 'Moved to trash by admin' } });
          K.toast(res.message || 'Moved to trash.'); await load(state.page); App.softRefresh();
        } else if (action === 'restore') {
          btn.disabled = true;
          const res = await K.api('/documents/' + doc.id + '/restore', { method: 'POST' });
          K.toast('Document restored to ' + doc.owner_name + '.'); await load(state.page); App.softRefresh();
        } else if (action === 'force') {
          if (!(await K.confirm({ title: 'Delete forever?', message: 'Permanently delete "' + doc.title + '" owned by ' + doc.owner_name + '? All encrypted versions, shares, and comments are removed. This cannot be undone.', confirmLabel: 'Delete forever', danger: true }))) return;
          btn.disabled = true;
          const res = await K.api('/documents/' + doc.id + '/force', { method: 'DELETE' });
          K.toast(res.message || 'Document permanently deleted.'); await load(state.page); App.softRefresh();
        }
      } catch (err) { btn.disabled = false; K.toast(err.message, 'error'); }
    });

    Admin.activeReload = () => load(state.page);
    await load(state.page);
  };

  Admin.rejectDialog = function (doc, onDone) {
    const body = '<form id="admin-reject-form" class="form-grid" novalidate><div class="alert alert-warning">' + K.icon('alert') + '<div>The owner and everyone with access get a notification with your reason.</div></div><div class="field"><label for="admin-reject-note">Reason for rejection</label><textarea id="admin-reject-note" name="note" rows="4" maxlength="500" required autofocus placeholder="What must change before this can be approved?"></textarea></div><div class="form-error-box" hidden></div><div class="modal-actions"><button type="button" class="btn btn-secondary" data-reject-cancel>Cancel</button><button type="submit" class="btn btn-danger">' + K.icon('x') + 'Reject document</button></div></form>';
    const m = K.modal({ title: 'Reject "' + doc.title + '"', subtitle: 'Owned by ' + doc.owner_name, size: 'md', body });
    const form = m.body.querySelector('#admin-reject-form');
    m.body.querySelector('[data-reject-cancel]').addEventListener('click', m.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const note = form.elements.note.value.trim();
      if (!note) { errBox.hidden = false; errBox.innerHTML = K.formError('Add a reason for rejecting the document.'); return; }
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true;
        const res = await K.api('/documents/' + doc.id + '/workflow', { method: 'POST', body: { action: 'reject', note } });
        m.close(); K.toast(res.message || 'Document rejected.'); if (onDone) onDone();
      } catch (err) { const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; errBox.hidden = false; errBox.innerHTML = K.formError(err.message); }
    });
  };

  // ---------------------------------------------------------------------
  // Categories & shared folders
  // ---------------------------------------------------------------------
  Admin.renderOrganize = async function (page) {
    page.innerHTML = '<div class="route-loading">' + K.skeleton(5) + '</div>';
    let meta;
    try { meta = await App.refreshMeta(true); } catch (err) { page.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load', err.message) + '</div>'; return; }
    if (App.route.path !== '/admin/organize') return;
    const cats = meta.categories || [];
    const globalFolders = (meta.folders || []).filter((f) => f.scope === 'global');
    const retentionLabel = (m) => { m = Number(m) || 0; if (!m) return 'No auto-retention'; return m >= 12 ? (m / 12 === Math.round(m / 12) ? (m / 12) + ' year' + (m / 12 === 1 ? '' : 's') : m + ' months') : m + ' month' + (m === 1 ? '' : 's'); };
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">Administration</p><h1 class="page-title">Categories &amp; folders</h1><p class="page-sub">Categories drive search, auto-classification, and retention. Shared folders give everyone a common filing structure.</p></div></div>' +
      '<div class="organize-grid" id="organize-body">' +
        '<section class="card"><div class="card-head"><div><h2>Categories</h2><p>' + cats.length + ' categor' + (cats.length === 1 ? 'y' : 'ies') + ' · retention schedules in months</p></div><button type="button" class="btn btn-primary btn-sm" id="add-category-btn">' + K.icon('plus') + 'New category</button></div>' +
          (cats.length ? '<div class="table-wrap"><table class="data-table"><thead><tr><th>Category</th><th>Description</th><th>Retention</th><th>Docs</th><th class="th-actions">Actions</th></tr></thead><tbody>' + cats.map((c) => '<tr><td><span class="cat-chip"><span class="cat-dot" style="background:' + K.esc(c.color) + '"></span><strong>' + K.esc(c.name) + '</strong></span></td><td class="td-wrap">' + K.esc(c.description || '-') + '</td><td class="nowrap">' + K.esc(retentionLabel(c.retention_months)) + '</td><td>' + Number(c.document_count || 0) + '</td><td><div class="row-actions"><button type="button" class="icon-btn" data-cat-edit="' + K.esc(c.id) + '" title="Edit category" aria-label="Edit ' + K.esc(c.name) + '">' + K.icon('edit') + '</button><button type="button" class="icon-btn icon-btn-danger" data-cat-delete="' + K.esc(c.id) + '" title="Delete category" aria-label="Delete ' + K.esc(c.name) + '">' + K.icon('trash') + '</button></div></td></tr>').join('') + '</tbody></table></div>' : K.empty('folder', 'No categories yet', 'Create a category such as Contracts, Finance, or Identity. Retention months control when documents are archived automatically.', '<button type="button" class="btn btn-primary" id="add-category-empty">' + K.icon('plus') + 'Create the first category</button>')) +
        '</section>' +
        '<section class="card"><div class="card-head"><div><h2>Shared folders</h2><p>' + globalFolders.length + ' folder' + (globalFolders.length === 1 ? '' : 's') + ' visible to every user. Personal folders are managed by each user.</p></div><button type="button" class="btn btn-primary btn-sm" id="add-global-folder-btn">' + K.icon('plus') + 'New shared folder</button></div>' +
          (globalFolders.length ? '<div class="table-wrap"><table class="data-table"><thead><tr><th>Folder</th><th>Scope</th><th>Docs</th><th class="th-actions">Actions</th></tr></thead><tbody>' + globalFolders.map((f) => '<tr><td><span class="cat-chip"><span class="cat-dot" style="background:' + K.esc(f.color || '#4f46e5') + '"></span>' + K.icon('folder') + '<strong>' + K.esc(f.name) + '</strong></span></td><td><span class="pill pill-role-user">Shared</span></td><td>' + Number(f.document_count || 0) + '</td><td><div class="row-actions"><button type="button" class="icon-btn" data-folder-edit="' + K.esc(f.id) + '" title="Edit folder" aria-label="Edit ' + K.esc(f.name) + '">' + K.icon('edit') + '</button><button type="button" class="icon-btn icon-btn-danger" data-folder-delete="' + K.esc(f.id) + '" title="Delete folder" aria-label="Delete ' + K.esc(f.name) + '">' + K.icon('trash') + '</button></div></td></tr>').join('') + '</tbody></table></div>' : K.empty('folder', 'No shared folders yet', 'Shared folders appear in every user\'s Folders page, so everybody can file documents in the same place.', '<button type="button" class="btn btn-primary" id="add-folder-empty">' + K.icon('plus') + 'Create a shared folder</button>')) +
        '</section>' +
      '</div>';

    const body = page.querySelector('#organize-body');
    const reload = async () => { await App.refreshMeta(true); App.renderRoute(); };
    const addCat = () => Admin.openCategoryModal(null, reload);
    const addFolder = () => Docs.openFolderModal(null, reload, 'global');
    ['#add-category-btn', '#add-category-empty'].forEach((sel) => { const el = page.querySelector(sel); if (el) el.addEventListener('click', addCat); });
    ['#add-global-folder-btn', '#add-folder-empty'].forEach((sel) => { const el = page.querySelector(sel); if (el) el.addEventListener('click', addFolder); });

    body.addEventListener('click', async (e) => {
      const ce = e.target.closest('[data-cat-edit]'); if (ce) { Admin.openCategoryModal(cats.find((c) => c.id === ce.dataset.catEdit), reload); return; }
      const cd = e.target.closest('[data-cat-delete]');
      if (cd) {
        const cat = cats.find((c) => c.id === cd.dataset.catDelete);
        if (!cat) return;
        if (!(await K.confirm({ title: 'Delete category?', message: 'Delete "' + cat.name + '"? Categories that are still used by any document (including trash) cannot be deleted. Reassign those documents first.', confirmLabel: 'Delete category', danger: true }))) return;
        try { const res = await K.api('/categories/' + cat.id, { method: 'DELETE' }); K.toast(res.message || 'Category deleted.'); reload(); } catch (err) { K.toast(err.message, 'error'); }
        return;
      }
      const fe = e.target.closest('[data-folder-edit]'); if (fe) { Docs.openFolderModal(globalFolders.find((f) => f.id === fe.dataset.folderEdit), reload); return; }
      const fd = e.target.closest('[data-folder-delete]');
      if (fd) { const folder = globalFolders.find((f) => f.id === fd.dataset.folderDelete); if (folder) Docs.deleteFolder(folder, reload); }
    });
  };

  Admin.openCategoryModal = function (cat, onSaved) {
    const editing = !!cat;
    const body =
      '<form id="category-form" class="form-grid" novalidate>' +
        '<div class="form-grid two"><div class="field"><label for="cat-name">Category name</label><input id="cat-name" name="name" type="text" maxlength="60" required autofocus value="' + K.esc(editing ? cat.name : '') + '" placeholder="e.g. Contracts"></div>' +
        '<div class="field"><label for="cat-color">Colour</label><input id="cat-color" name="color" type="color" value="' + K.esc(editing ? cat.color : '#4f46e5') + '"></div></div>' +
        '<div class="field"><label for="cat-desc">Description <span class="label-optional">optional</span></label><input id="cat-desc" name="description" type="text" maxlength="240" value="' + K.esc(editing ? (cat.description || '') : '') + '" placeholder="What belongs in this category?"></div>' +
        '<div class="field"><label for="cat-retention">Retention schedule (months)</label><input id="cat-retention" name="retention_months" type="number" min="0" max="1200" value="' + K.esc(editing ? cat.retention_months : 0) + '"><span class="field-hint">0 means no automatic retention. Otherwise documents are archived when they reach this age, and archived documents move to trash after the archive grace period set in Settings. Legal holds always win.</span></div>' +
        '<div class="form-error-box" hidden></div><div class="modal-actions"><button type="button" class="btn btn-secondary" data-cat-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-primary">' + K.icon('check') + (editing ? 'Save category' : 'Create category') + '</button></div>' +
      '</form>';
    const m = K.modal({ title: editing ? 'Edit category' : 'New category', subtitle: 'Changing retention recalculates the retention date on every document in this category.', size: 'md', body });
    const form = m.body.querySelector('#category-form');
    m.body.querySelector('[data-cat-cancel]').addEventListener('click', m.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const payload = { name: form.elements.name.value.trim(), color: form.elements.color.value, description: form.elements.description.value.trim(), retention_months: Number(form.elements.retention_months.value) || 0 };
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true;
        const res = editing ? await K.api('/categories/' + cat.id, { method: 'PUT', body: payload }) : await K.api('/categories', { method: 'POST', body: payload });
        m.close(); K.toast(res.message || (editing ? 'Category updated.' : 'Category created.')); if (onSaved) onSaved();
      } catch (err) { const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; errBox.hidden = false; errBox.innerHTML = K.formError(err.message); }
    });
  };

  // ---------------------------------------------------------------------
  // Settings
  // ---------------------------------------------------------------------
  Admin.renderSettings = async function (page) {
    page.innerHTML = '<div class="route-loading">' + K.skeleton(6) + '</div>';
    let res;
    try { res = await K.api('/admin/settings'); } catch (err) { page.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load settings', err.message) + '</div>'; return; }
    if (App.route.path !== '/admin/settings') return;
    const s = res.data.settings, sys = res.data.system;
    const currencies = ['USD', 'EUR', 'GBP', 'PKR', 'AED', 'SAR', 'CNY', 'INR', 'CAD', 'AUD'];
    const num = (name, label, value, min, max, hint, unit) => '<div class="field"><label for="set-' + name + '">' + K.esc(label) + (unit ? ' <span class="label-optional">(' + K.esc(unit) + ')</span>' : '') + '</label><input id="set-' + name + '" name="' + name + '" type="number" min="' + min + '" max="' + max + '" step="1" value="' + K.esc(value) + '" required>' + (hint ? '<span class="field-hint">' + K.esc(hint) + '</span>' : '') + '</div>';
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">Administration</p><h1 class="page-title">System settings</h1><p class="page-sub">Upload rules, security policy, retention, backups, and cost display - applied to the whole workspace.</p></div></div>' +
      Admin.driverBanner(sys) +
      '<div class="settings-layout">' +
        '<form id="settings-form" class="settings-form" novalidate>' +
          '<section class="card card-pad"><div class="settings-section-head"><span class="section-icon">' + K.icon('upload') + '</span><div><h2>Uploads &amp; storage</h2><p>File types, size caps, and default user quota.</p></div></div>' +
            '<div class="field"><label>Allowed file types</label><div class="ext-grid">' + res.data.assignable_extensions.map((ext) => '<label class="ext-option"><input type="checkbox" name="allowed_extensions" value="' + K.esc(ext) + '"' + (s.allowed_extensions.includes(ext) ? ' checked' : '') + '><span>' + K.esc(ext.toUpperCase()) + '</span></label>').join('') + '</div><span class="field-hint">PDF, DOCX, and images are validated by content. TXT, MD, and CSV are treated as plain text. DOCX files with macros, embedded objects, or external linked content are always rejected.</span></div>' +
            '<div class="form-grid two">' + num('max_file_size_mb', 'Maximum file size', s.max_file_size_mb, 1, 200, 'Capped by PHP upload_max_filesize = ' + sys.upload_max_filesize + ' and post_max_size = ' + sys.post_max_size + '.', 'MB') + num('default_storage_limit_mb', 'Default storage limit', s.default_storage_limit_mb, 1, 10485760, 'Used for new users and for accounts without a custom limit. 102400 MB = 100 GB.', 'MB') + '</div>' +
          '</section>' +
          '<section class="card card-pad"><div class="settings-section-head"><span class="section-icon tone-amber">' + K.icon('shield') + '</span><div><h2>Authentication &amp; sessions</h2><p>OTP login, inactivity timeout, and account lockout.</p></div></div>' +
            '<label class="check-label toggle-line"><input type="checkbox" name="force_2fa"' + (s.force_2fa ? ' checked' : '') + '><span><strong>Require two-factor authentication</strong><small>Every sign-in asks for a 6-digit code sent by email. Users cannot switch 2FA off in their profile while this is on.</small></span></label>' +
            '<div class="form-grid two">' + num('session_idle_minutes', 'Session idle timeout', s.session_idle_minutes, 5, 1440, 'A session ends after this much inactivity.', 'minutes') + num('session_ttl_hours', 'Maximum session length', s.session_ttl_hours, 1, 168, 'Hard limit on a JWT session, even with activity.', 'hours') + num('max_failed_logins', 'Failed logins before lockout', s.max_failed_logins, 3, 20, 'Wrong passwords allowed before the account locks.', 'attempts') + num('lockout_minutes', 'Account lockout duration', s.lockout_minutes, 1, 1440, 'How long the account stays locked.', 'minutes') + '</div>' +
          '</section>' +
          '<section class="card card-pad"><div class="settings-section-head"><span class="section-icon tone-blue">' + K.icon('archive') + '</span><div><h2>Retention &amp; trash</h2><p>Category retention schedules archive documents; this controls what happens next. Run <code>kaghaz.Cron</code> on a schedule to apply it.</p></div></div>' +
            '<div class="form-grid two">' + num('trash_retention_days', 'Trash retention', s.trash_retention_days, 1, 3650, 'Deleted documents older than this are permanently purged by cron. Legal holds skip this.', 'days') + num('archive_purge_days', 'Archive grace period', s.archive_purge_days, 1, 3650, 'Archived documents move to trash after this long.', 'days') + '</div>' +
          '</section>' +
          '<section class="card card-pad"><div class="settings-section-head"><span class="section-icon tone-plum">' + K.icon('database') + '</span><div><h2>Scheduled backups</h2><p>Backup ZIPs contain all collections plus every encrypted version file.</p></div></div>' +
            '<label class="check-label toggle-line"><input type="checkbox" name="auto_backup_enabled"' + (s.auto_backup_enabled ? ' checked' : '') + '><span><strong>Enable scheduled backups</strong><small>Cron creates a backup when the interval has passed. You can also create one at any time from Backups.</small></span></label>' +
            '<div class="form-grid two">' + num('backup_interval_hours', 'Backup interval', s.backup_interval_hours, 1, 720, 'Minimum time between scheduled backups.', 'hours') + num('backup_keep', 'Backups to keep', s.backup_keep, 1, 100, 'Older scheduled/manual backups beyond this count are removed.', 'files') + '</div>' +
            '<div class="code-row"><code>' + K.esc(sys.cron_command) + '</code><span class="field-hint">Add this command to cron, for example every hour: <code>0 * * * * cd ' + K.esc((location.origin || '').replace(/^https?:\/\//, '') ? '/path/to/kaghaz' : '/path/to/kaghaz') + ' &amp;&amp; php bin/cron.php</code></span></div>' +
          '</section>' +
          '<section class="card card-pad"><div class="settings-section-head"><span class="section-icon tone-teal">' + K.icon('chart') + '</span><div><h2>Cost display</h2><p>Used for the estimated monthly storage cost in reports.</p></div></div>' +
            '<div class="form-grid two"><div class="field"><label for="set-currency">Currency</label><select id="set-currency" name="currency">' + currencies.map((c) => '<option value="' + c + '"' + (s.currency === c ? ' selected' : '') + '>' + c + '</option>').join('') + '</select></div>' +
            '<div class="field"><label for="set-storage_cost_per_gb">Storage cost per GB <span class="label-optional">(per month)</span></label><input id="set-storage_cost_per_gb" name="storage_cost_per_gb" type="number" min="0" max="10000" step="0.01" value="' + K.esc(s.storage_cost_per_gb) + '"><span class="field-hint">Display estimate only. Kaghaz does not bill users.</span></div></div>' +
          '</section>' +
          '<div class="form-error-box" hidden></div>' +
          '<div class="settings-save-bar"><span class="field-hint">Changes apply to new and existing sessions immediately, except session length which applies to new sign-ins.</span><button type="submit" class="btn btn-primary btn-lg">' + K.icon('check') + 'Save all settings</button></div>' +
        '</form>' +
        '<aside class="settings-side"><section class="card card-pad"><h3>' + K.icon('info') + 'Runtime status</h3><dl class="fact-list">' +
          '<div><dt>Database driver</dt><dd>' + K.esc(sys.data_driver === 'deta' ? 'Deta Base-compatible API' : 'Local JSON files') + '</dd></div>' +
          '<div><dt>Deta Base keys</dt><dd>' + (sys.deta_configured ? 'Configured' : 'Not configured') + '</dd></div>' +
          '<div><dt>API base URL</dt><dd class="break-all">' + K.esc(sys.deta_base_url) + '</dd></div>' +
          '<div><dt>ClamAV</dt><dd>' + (sys.engines.clamav ? 'Installed' : 'Not installed') + '</dd></div>' +
          '<div><dt>Tesseract OCR</dt><dd>' + (sys.engines.tesseract ? 'Installed' : 'Not installed') + '</dd></div>' +
          '<div><dt>pdftotext</dt><dd>' + (sys.engines.pdftotext ? 'Installed' : 'Not installed') + '</dd></div>' +
          '<div><dt>Runtime version</dt><dd>' + K.esc(sys.php_version) + '</dd></div>' +
          '<div><dt>Storage directory</dt><dd>' + (sys.storage_dir_writable ? 'Writable' : 'Not writable') + '</dd></div>' +
          '<div><dt>Backup directory</dt><dd>' + (sys.backup_dir_writable ? 'Writable' : 'Not writable') + '</dd></div>' +
          '<div><dt>Latest backup</dt><dd>' + (sys.latest_backup ? K.esc(K.fmtDate(sys.latest_backup.created_at, 'datetime')) : 'None yet') + '</dd></div>' +
        '</dl></section>' +
        '<section class="card card-pad side-tip"><h3>' + K.icon('sparkles') + 'How retention works</h3><ol class="ordered-tips"><li>Each category has a retention schedule in months.</li><li>A document gets a <em>retention until</em> date when it is uploaded or re-categorised.</li><li>Cron archives documents past that date; they disappear from active lists but stay searchable to admins.</li><li>After the archive grace period they move to trash. After trash retention they are purged - unless a legal hold is active.</li><li>Owners get notifications at each step.</li></ol></section>' +
        '</aside>' +
      '</div>';

    const form = page.querySelector('#settings-form');
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const fd = new FormData(form);
      const payload = {};
      res.data.assignable_extensions.forEach((ext) => { if (fd.getAll('allowed_extensions').includes(ext)) (payload.allowed_extensions = payload.allowed_extensions || []).push(ext); });
      ['max_file_size_mb', 'default_storage_limit_mb', 'session_idle_minutes', 'session_ttl_hours', 'max_failed_logins', 'lockout_minutes', 'trash_retention_days', 'archive_purge_days', 'backup_interval_hours', 'backup_keep'].forEach((key) => { payload[key] = Number(form.elements[key].value); });
      payload.storage_cost_per_gb = Number(form.elements.storage_cost_per_gb.value);
      payload.currency = form.elements.currency.value;
      payload.force_2fa = form.elements.force_2fa.checked;
      payload.auto_backup_enabled = form.elements.auto_backup_enabled.checked;
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Saving...';
        const out = await K.api('/admin/settings', { method: 'PUT', body: payload });
        K.toast(out.message || 'Settings saved.');
        await App.refreshMe().catch(() => {});
        App.renderRoute();
      } catch (err) { const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; btn.innerHTML = K.icon('check') + 'Save all settings'; errBox.hidden = false; errBox.innerHTML = K.formError(err.message); errBox.scrollIntoView({ block: 'nearest', behavior: 'smooth' }); }
    });
  };

  // ---------------------------------------------------------------------
  // Audit log
  // ---------------------------------------------------------------------
  Admin.renderAudit = async function (page, query) {
    const filters = { q: query.q || '', action: query.action || '', actor: query.actor || '', from: query.from || '', to: query.to || '' };
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">Administration</p><h1 class="page-title">Audit log</h1><p class="page-sub">Who uploaded, edited, downloaded, shared, approved, or deleted anything - in a SHA-256 hash chain.</p></div>' +
      '<div class="page-actions"><button type="button" class="btn btn-secondary" id="audit-verify-btn">' + K.icon('shield') + 'Verify chain</button><button type="button" class="btn btn-secondary" id="audit-export-csv">' + K.icon('download') + 'Export CSV</button><button type="button" class="btn btn-primary" id="audit-export-pdf">' + K.icon('download') + 'Export PDF</button></div></div>' +
      '<div id="audit-verify-result"></div>' +
      '<form class="card filter-card" id="audit-filters"><div class="filters-grid">' +
        '<div class="field"><label for="af-q">Search</label><input id="af-q" name="q" type="search" value="' + K.esc(filters.q) + '" placeholder="Actor, action, details, IP"></div>' +
        '<div class="field"><label for="af-action">Action</label><select id="af-action" name="action"><option value="">All actions</option></select></div>' +
        '<div class="field"><label for="af-actor">Actor</label><input id="af-actor" name="actor" type="search" value="' + K.esc(filters.actor) + '" placeholder="Name or user ID"></div>' +
        '<div class="field"><label for="af-from">From</label><input id="af-from" name="from" type="date" value="' + K.esc(filters.from) + '"></div>' +
        '<div class="field"><label for="af-to">To</label><input id="af-to" name="to" type="date" value="' + K.esc(filters.to) + '"></div>' +
        '<div class="field field-actions"><button type="submit" class="btn btn-primary">' + K.icon('filter') + 'Apply</button><button type="button" class="btn btn-ghost" id="af-clear">Clear</button></div>' +
      '</div></form><div id="audit-results">' + K.skeleton(6) + '</div>';

    const form = page.querySelector('#audit-filters');
    const results = page.querySelector('#audit-results');
    const state = { filters: Object.assign({}, filters), page: Number(query.page) || 1, actionsLoaded: false };
    const readForm = () => { const fd = new FormData(form); state.filters = { q: String(fd.get('q') || '').trim(), action: String(fd.get('action') || ''), actor: String(fd.get('actor') || '').trim(), from: String(fd.get('from') || ''), to: String(fd.get('to') || '') }; };

    const syncUrl = () => {
      const params = Object.assign({}, state.filters);
      if (state.page > 1) params.page = String(state.page);
      const qs = K.query(params);
      history.replaceState(null, '', location.pathname + '#/admin/audit' + (qs ? '?' + qs : ''));
    };

    const load = async (pageNum) => {
      state.page = Math.max(1, Number(pageNum) || 1);
      results.innerHTML = K.skeleton(6);
      let res;
      try { res = await K.api('/admin/audit?' + K.query(Object.assign({}, state.filters, { page: state.page, per_page: 25 }))); } catch (err) { results.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load the audit log', err.message) + '</div>'; return; }
      if (!state.actionsLoaded) {
        const sel = form.elements.action;
        res.actions.forEach((action) => { const opt = document.createElement('option'); opt.value = action; opt.textContent = action; sel.appendChild(opt); });
        sel.value = state.filters.action;
        state.actionsLoaded = true;
      }
      if (!res.items.length) { results.innerHTML = '<div class="card">' + K.empty('activity', 'No audit entries match these filters', 'Try clearing filters or widening the date range.') + '</div>'; return; }
      const start = (res.page - 1) * res.per_page + 1;
      const end = Math.min(res.total, start + res.items.length - 1);
      results.innerHTML = '<div class="list-summary"><span>Showing <strong>' + start + '-' + end + '</strong> of <strong>' + res.total + '</strong> entries, newest first</span><span class="list-summary-note">' + K.icon('shield') + 'Hash chain protects every entry from silent edits.</span></div>' +
        '<div class="card table-card"><div class="table-wrap"><table class="data-table audit-table"><thead><tr><th>Time (UTC)</th><th>Actor</th><th>Action</th><th>Entity</th><th>Details</th><th>IP</th><th>Hash</th></tr></thead><tbody>' +
        res.items.map((log) => '<tr><td class="nowrap mono-sm">' + K.esc(String(log.created_at || '').replace('T', ' ').slice(0, 19)) + '</td>' +
          '<td><strong>' + K.esc(log.actor_name) + '</strong><span class="cell-sub mono-sm">' + K.esc(log.actor_id) + '</span></td>' +
          '<td><span class="action-tag">' + K.esc(log.action) + '</span></td>' +
          '<td class="mono-sm">' + K.esc(log.entity_type) + '<span class="cell-sub">' + K.esc(log.entity_id) + '</span></td>' +
          '<td class="td-details">' + K.esc(Docs.detailsText(log.details) || '-') + '</td>' +
          '<td class="mono-sm nowrap">' + K.esc(log.ip || '-') + '</td>' +
          '<td><code class="hash-short" title="Full hash: ' + K.esc(log.hash) + '">' + K.esc(String(log.hash || '').slice(0, 12)) + '...</code></td></tr>').join('') +
        '</tbody></table></div></div>' +
        (res.pages > 1 ? '<div class="pagination"><button type="button" class="btn btn-secondary btn-sm" data-page="' + (res.page - 1) + '"' + (res.page <= 1 ? ' disabled' : '') + '>' + K.icon('chevronLeft') + 'Previous</button><span>Page <strong>' + res.page + '</strong> of ' + res.pages + '</span><button type="button" class="btn btn-secondary btn-sm" data-page="' + (res.page + 1) + '"' + (res.page >= res.pages ? ' disabled' : '') + '>Next' + K.icon('chevronRight') + '</button></div>' : '');
    };

    form.addEventListener('submit', (e) => { e.preventDefault(); readForm(); state.page = 1; syncUrl(); load(1); });
    page.querySelector('#af-clear').addEventListener('click', () => { form.reset(); readForm(); state.page = 1; syncUrl(); load(1); });
    results.addEventListener('click', async (e) => {
      const btn = e.target.closest('[data-page]');
      if (btn && !btn.disabled) { state.page = Number(btn.dataset.page); syncUrl(); await load(state.page); window.scrollTo({ top: 0, behavior: 'smooth' }); }
    });

    page.querySelector('#audit-verify-btn').addEventListener('click', async () => {
      const holder = page.querySelector('#audit-verify-result');
      holder.innerHTML = K.loadingHtml('Checking the SHA-256 chain...');
      try {
        const res = await K.api('/admin/audit/verify');
        const v = res.data;
        if (v.ok) holder.innerHTML = '<div class="alert alert-success" role="status">' + K.icon('shield') + '<div><strong>Hash chain intact.</strong> ' + v.count + ' entries verified. Head hash <code>' + K.esc(String(v.head_hash || '').slice(0, 24)) + '...</code>. Checked ' + K.esc(K.fmtDate(v.verified_at, 'datetime')) + '.</div></div>';
        else holder.innerHTML = '<div class="alert alert-danger" role="alert">' + K.icon('alert') + '<div><strong>Chain verification failed at entry ' + v.broken_at + ' of ' + v.count + '.</strong> Entry <code>' + K.esc(v.broken_id || '') + '</code> (' + K.esc(v.broken_at_time || '') + ') does not match its hash or previous hash. The audit log may have been edited outside the app.</div></div>';
      } catch (err) { holder.innerHTML = '<div class="alert alert-danger" role="alert">' + K.icon('alert') + '<div>Verification could not run: ' + K.esc(err.message) + '</div></div>'; }
    });

    const exportLog = (format) => {
      readForm();
      K.download('/admin/audit/export?' + K.query(Object.assign({ format }, state.filters)));
      K.toast('Building the ' + format.toUpperCase() + ' audit export...', 'info');
    };
    page.querySelector('#audit-export-csv').addEventListener('click', () => exportLog('csv'));
    page.querySelector('#audit-export-pdf').addEventListener('click', () => exportLog('pdf'));

    Admin.activeReload = () => load(state.page);
    await load(state.page);
  };

  // ---------------------------------------------------------------------
  // Backups
  // ---------------------------------------------------------------------
  Admin.renderBackups = async function (page) {
    page.innerHTML = '<div class="route-loading">' + K.skeleton(5) + '</div>';
    let res;
    try { res = await K.api('/admin/backups'); } catch (err) { page.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load backups', err.message) + '</div>'; return; }
    if (App.route.path !== '/admin/backups') return;
    const data = res.data, items = data.items, sch = data.schedule;
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">Administration</p><h1 class="page-title">Backups &amp; restore</h1><p class="page-sub">A backup ZIP contains every database collection and every encrypted file version. Restoring replaces the whole workspace.</p></div>' +
      '<div class="page-actions"><label class="btn btn-secondary" for="restore-backup-input">' + K.icon('upload') + 'Restore from file</label><input type="file" id="restore-backup-input" class="sr-only" accept=".zip,application/zip"><button type="button" class="btn btn-primary" id="create-backup-btn">' + K.icon('database') + 'Create backup now</button></div></div>' +
      '<div class="alert alert-warning">' + K.icon('alert') + '<div><strong>Restore is destructive.</strong> It replaces all users, documents, versions, shares, settings, and audit logs with the backup contents. Kaghaz automatically creates a safety backup first and validates the archive before changing anything. Files are stored encrypted, so backups stay encrypted at rest.</div></div>' +
      '<div class="backup-stats">' +
        '<div class="card card-pad backup-stat"><span class="kpi-icon tone-plum">' + K.icon('clock') + '</span><div><p class="kpi-label">Schedule</p><p class="backup-stat-value">' + (sch.enabled ? 'Every ' + sch.interval_hours + ' hour' + (sch.interval_hours === 1 ? '' : 's') : 'Disabled') + '</p><p class="kpi-note">Keeps the newest ' + sch.keep + ' backups. Cron triggers due runs.</p></div></div>' +
        '<div class="card card-pad backup-stat"><span class="kpi-icon tone-green">' + K.icon('database') + '</span><div><p class="kpi-label">Latest backup</p><p class="backup-stat-value">' + (sch.latest ? K.esc(K.fmtDate(sch.latest.created_at, 'datetime')) : 'None yet') + '</p><p class="kpi-note">' + (sch.latest ? K.esc(sch.latest.name) + ' · ' + fmt(sch.latest.size) : 'Create your first backup now.') + '</p></div></div>' +
        '<div class="card card-pad backup-stat"><span class="kpi-icon tone-blue">' + K.icon('settings') + '</span><div><p class="kpi-label">Cron command</p><code class="cron-snippet">' + K.esc(sch.cron_command) + '</code><p class="kpi-note">Also handles expiry reminders and retention.</p></div></div>' +
      '</div>' +
      '<div id="backup-results">' + (items.length ? Admin.backupsTable(items) : '<div class="card">' + K.empty('database', 'No backups yet', 'Create a backup now, or run the scheduled cron job to start automatic backups.') + '</div>') + '</div>';

    const results = page.querySelector('#backup-results');
    const reload = () => App.renderRoute();

    page.querySelector('#create-backup-btn').addEventListener('click', async (e) => {
      const btn = e.currentTarget; btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Creating backup...';
      try { const out = await K.api('/admin/backups', { method: 'POST' }); K.toast('Backup created: ' + out.backup.name); reload(); }
      catch (err) { btn.disabled = false; btn.innerHTML = K.icon('database') + 'Create backup now'; K.toast(err.message, 'error'); }
    });

    results.addEventListener('click', async (e) => {
      const btn = e.target.closest('[data-baction]');
      if (!btn) return;
      const name = btn.dataset.name;
      if (btn.dataset.baction === 'download') { K.download('/admin/backups/' + encodeURIComponent(name) + '/download'); return; }
      if (btn.dataset.baction === 'restore') { Admin.restoreByName(name); return; }
      if (btn.dataset.baction === 'delete') {
        if (!(await K.confirm({ title: 'Delete backup?', message: 'Delete "' + name + '"? This does not touch live data, but the backup archive cannot be recovered.', confirmLabel: 'Delete backup', danger: true }))) return;
        try { const out = await K.api('/admin/backups/' + encodeURIComponent(name), { method: 'DELETE' }); K.toast(out.message || 'Backup deleted.'); reload(); } catch (err) { K.toast(err.message, 'error'); }
      }
    });

    page.querySelector('#restore-backup-input').addEventListener('change', (e) => {
      const file = e.target.files && e.target.files[0];
      e.target.value = '';
      if (file) Admin.restoreFromFile(file);
    });
  };

  Admin.backupsTable = function (items) {
    const kindLabel = { manual: 'Manual', scheduled: 'Scheduled', safety: 'Safety copy' };
    return '<div class="card table-card"><div class="table-wrap"><table class="data-table"><thead><tr><th>Backup file</th><th>Kind</th><th>Created</th><th>Size</th><th class="th-actions">Actions</th></tr></thead><tbody>' +
      items.map((b) => '<tr><td><div class="table-doc"><span class="backup-file-icon">' + K.icon('database') + '</span><div><strong class="mono-sm">' + K.esc(b.name) + '</strong><span>' + K.esc(K.timeAgo(b.created_at)) + '</span></div></div></td>' +
        '<td><span class="pill ' + (b.kind === 'safety' ? 'pill-draft' : b.kind === 'scheduled' ? 'pill-approved' : 'pill-role-user') + '"><span class="pill-dot"></span>' + K.esc(kindLabel[b.kind] || b.kind) + '</span></td>' +
        '<td class="nowrap">' + K.esc(K.fmtDate(b.created_at, 'datetime')) + '</td><td class="nowrap">' + fmt(b.size) + '</td>' +
        '<td><div class="row-actions"><button type="button" class="btn btn-secondary btn-xs" data-baction="download" data-name="' + K.esc(b.name) + '">' + K.icon('download') + 'Download</button><button type="button" class="btn btn-secondary btn-xs" data-baction="restore" data-name="' + K.esc(b.name) + '">' + K.icon('restore') + 'Restore</button><button type="button" class="icon-btn icon-btn-danger" data-baction="delete" data-name="' + K.esc(b.name) + '" title="Delete backup" aria-label="Delete backup ' + K.esc(b.name) + '">' + K.icon('trash') + '</button></div></td></tr>').join('') +
      '</tbody></table></div></div>';
  };

  Admin.restoreConfirm = function (label, run) {
    const body = '<form id="restore-confirm-form" class="form-grid" novalidate><div class="alert alert-danger">' + K.icon('alert') + '<div><strong>This replaces the live workspace.</strong> All users, documents, versions, settings, and audit logs will be replaced by the backup contents. A safety backup of the current state is created first.</div></div>' +
      '<div class="selected-file">' + K.icon('database') + '<div><strong>' + K.esc(label) + '</strong><span>Validated before restore</span></div></div>' +
      '<div class="field"><label for="restore-confirm-text">Type RESTORE to continue</label><input id="restore-confirm-text" name="confirm" type="text" autocomplete="off" required placeholder="RESTORE"></div>' +
      '<div class="form-error-box" hidden></div><div class="modal-actions"><button type="button" class="btn btn-secondary" data-restore-cancel>Cancel</button><button type="submit" class="btn btn-danger">' + K.icon('restore') + 'Restore workspace</button></div></form>';
    const m = K.modal({ title: 'Restore this backup?', subtitle: 'This cannot be undone without the safety backup.', size: 'md', body });
    const form = m.body.querySelector('#restore-confirm-form');
    form.elements.confirm.addEventListener('input', () => { form.querySelector('button[type="submit"]').disabled = form.elements.confirm.value.trim().toUpperCase() !== 'RESTORE'; });
    form.querySelector('button[type="submit"]').disabled = true;
    m.body.querySelector('[data-restore-cancel]').addEventListener('click', m.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      if (form.elements.confirm.value.trim().toUpperCase() !== 'RESTORE') { errBox.hidden = false; errBox.innerHTML = K.formError('Type RESTORE to confirm.'); return; }
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Restoring...';
        const out = await run();
        m.close();
        Admin.restoreResult(out);
      } catch (err) {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; btn.innerHTML = K.icon('restore') + 'Restore workspace';
        errBox.hidden = false; errBox.innerHTML = K.formError(err.message);
      }
    });
  };

  Admin.restoreResult = function (out) {
    const counts = out.counts || {};
    const body = '<div class="restore-result"><div class="restore-check">' + K.icon('check') + '</div><h3>Backup restored</h3><p>' + K.esc(out.message || 'The workspace was restored from the backup.') + '</p>' +
      '<div class="restore-stats">' + Object.keys(counts).map((key) => '<div><strong>' + counts[key] + '</strong><span>' + K.esc(key.replace(/_/g, ' ')) + '</span></div>').join('') + '<div><strong>' + (out.files || 0) + '</strong><span>encrypted files</span></div></div>' +
      (out.safety_backup ? '<p class="side-hint">Safety copy of the previous state: <code>' + K.esc(out.safety_backup) + '</code></p>' : '') +
      (out.reauth_required ? '<div class="alert alert-warning">' + K.icon('info') + '<div>Your admin account is not present in the restored data. Reload and sign in with a restored admin account.</div></div>' : '') +
      '<div class="modal-actions"><button type="button" class="btn btn-primary btn-lg" data-reload-after-restore>Reload workspace</button></div></div>';
    const m = K.modal({ title: 'Restore complete', size: 'md', body });
    m.body.querySelector('[data-reload-after-restore]').addEventListener('click', () => { m.close(); location.reload(); });
  };

  Admin.restoreByName = function (name) {
    Admin.restoreConfirm(name, () => K.api('/admin/backups/restore', { method: 'POST', body: { name } }));
  };

  Admin.restoreFromFile = function (file) {
    if (!/\.zip$/i.test(file.name)) { K.toast('Choose a Kaghaz backup .zip file.', 'error'); return; }
    Admin.restoreConfirm(file.name + ' · ' + fmt(file.size), () => {
      const fd = new FormData();
      fd.append('file', file, file.name);
      return K.api('/admin/backups/restore', { method: 'POST', formData: fd });
    });
  };

  // ---------------------------------------------------------------------
  // eDiscovery
  // ---------------------------------------------------------------------
  Admin.renderEdiscovery = async function (page, query) {
    const filters = { q: query.q || '', category: query.category || '', status: query.status || '', from: query.from || '', to: query.to || '', legal_hold: query.legal_hold || '' };
    let meta;
    try { meta = await App.refreshMeta(true); } catch (err) { meta = { categories: [] }; }
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">Administration · Compliance</p><h1 class="page-title">eDiscovery</h1><p class="page-sub">Search every document - active, archived, and in trash - for legal investigations. Export metadata and decrypted copies in one ZIP.</p></div>' +
      '<div class="page-actions"><button type="button" class="btn btn-primary" id="ediscovery-export">' + K.icon('download') + 'Export results ZIP</button></div></div>' +
      '<div class="alert alert-info">' + K.icon('scale') + '<div><strong>How this supports legal requests.</strong> Searches cover titles, descriptions, tags, owner names, categories, and extracted text, including deleted and archived records. The export ZIP contains <code>documents.csv</code>, <code>manifest.json</code>, and decrypted current-version files. Every export is recorded in the audit log. Handle exports under your legal-hold and privacy procedures.</div></div>' +
      '<form class="card filter-card" id="ediscovery-filters"><div class="filters-grid">' +
        '<div class="field"><label for="ed-q">Search terms</label><input id="ed-q" name="q" type="search" value="' + K.esc(filters.q) + '" placeholder="Words from the title or text inside the document"></div>' +
        '<div class="field"><label for="ed-category">Category</label><select id="ed-category" name="category"><option value="">All categories</option>' + (meta.categories || []).map((c) => '<option value="' + K.esc(c.id) + '"' + (filters.category === c.id ? ' selected' : '') + '>' + K.esc(c.name) + '</option>').join('') + '</select></div>' +
        '<div class="field"><label for="ed-status">Workflow status</label><select id="ed-status" name="status"><option value="">Any status</option>' + ['draft', 'review', 'approved', 'published', 'rejected'].map((s) => '<option value="' + s + '"' + (filters.status === s ? ' selected' : '') + '>' + K.statusMeta(s).label + '</option>').join('') + '</select></div>' +
        '<div class="field"><label for="ed-hold">Legal hold</label><select id="ed-hold" name="legal_hold"><option value="">Any</option><option value="1"' + (filters.legal_hold === '1' ? ' selected' : '') + '>On legal hold</option><option value="0"' + (filters.legal_hold === '0' ? ' selected' : '') + '>Not on hold</option></select></div>' +
        '<div class="field"><label for="ed-from">Created from</label><input id="ed-from" name="from" type="date" value="' + K.esc(filters.from) + '"></div>' +
        '<div class="field"><label for="ed-to">Created to</label><input id="ed-to" name="to" type="date" value="' + K.esc(filters.to) + '"></div>' +
        '<div class="field field-actions"><button type="submit" class="btn btn-primary">' + K.icon('search') + 'Search</button><button type="button" class="btn btn-ghost" id="ed-clear">Clear</button></div>' +
      '</div></form><div id="ediscovery-results">' + K.skeleton(5) + '</div>';

    const form = page.querySelector('#ediscovery-filters');
    const results = page.querySelector('#ediscovery-results');
    const state = { filters: Object.assign({}, filters), active: true };
    const readForm = () => { const fd = new FormData(form); state.filters = { q: String(fd.get('q') || '').trim(), category: String(fd.get('category') || ''), status: String(fd.get('status') || ''), from: String(fd.get('from') || ''), to: String(fd.get('to') || ''), legal_hold: String(fd.get('legal_hold') || '') }; };
    const syncUrl = () => { const qs = K.query(state.filters); history.replaceState(null, '', location.pathname + '#/admin/ediscovery' + (qs ? '?' + qs : '')); };

    const load = async () => {
      results.innerHTML = K.skeleton(5);
      let res;
      try { res = await K.api('/admin/ediscovery?' + K.query(Object.assign({}, state.filters, { limit: 100 }))); } catch (err) { results.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Search failed', err.message) + '</div>'; return; }
      state.active = true;
      if (!res.items.length) { results.innerHTML = '<div class="card">' + K.empty('scale', 'No documents match this search', 'Search includes active, archived, and trashed documents. Try fewer or broader terms.'); return; }
      const rows = res.items.map((doc) => {
        const flags = [];
        if (doc.legal_hold) flags.push('<span class="mini-badge hold"><span class="mini-badge-icon">' + K.icon('lock') + '</span>Hold</span>');
        if (doc.deleted_at) flags.push('<span class="mini-badge deleted"><span class="mini-badge-icon">' + K.icon('trash') + '</span>Trash</span>');
        if (doc.archived_at) flags.push('<span class="mini-badge"><span class="mini-badge-icon">' + K.icon('archive') + '</span>Archived</span>');
        if (doc.esign) flags.push('<span class="mini-badge signed"><span class="mini-badge-icon">' + K.icon('check') + '</span>Signed</span>');
        return '<tr data-doc-id="' + K.esc(doc.id) + '"><td><div class="table-doc">' + Docs.glyph(doc.extension, true) + '<div><strong>' + K.esc(doc.title) + '</strong><span>' + K.esc(doc.owner_name) + ' · ' + K.esc(doc.original_name) + ' · ' + fmt(doc.size) + '</span></div></div></td>' +
          '<td>' + Docs.categoryChip(doc) + '</td><td><span class="pill-row">' + K.statusPill(doc.status) + flags.join('') + '</span></td>' +
          '<td class="nowrap">' + K.esc(K.fmtDate(doc.created_at, 'date')) + '</td><td class="nowrap">' + K.esc(K.timeAgo(doc.updated_at)) + '</td>' +
          '<td><div class="row-actions"><button type="button" class="icon-btn" data-ed-open title="Open document" aria-label="Open ' + K.esc(doc.title) + '">' + K.icon('eye') + '</button></div></td></tr>';
      }).join('');
      results.innerHTML = '<div class="list-summary"><span><strong>' + res.total + '</strong> matching document' + (res.total === 1 ? '' : 's') + (res.truncated ? ' · first ' + res.returned + ' shown' : '') + '</span><span class="list-summary-note">' + (res.truncated ? 'The export includes every match, not only the rows shown here.' : 'Includes trash, archived, and legal-hold records.') + '</span></div>' +
        '<div class="card table-card"><div class="table-wrap"><table class="data-table"><thead><tr><th>Document</th><th>Category</th><th>Status &amp; flags</th><th>Created</th><th>Updated</th><th class="th-actions">Open</th></tr></thead><tbody>' + rows + '</tbody></table></div></div>';
      results.querySelectorAll('tr[data-doc-id]').forEach((row) => row.querySelector('[data-ed-open]').addEventListener('click', () => Docs.openDetail(row.dataset.docId)));
    };

    form.addEventListener('submit', (e) => { e.preventDefault(); readForm(); syncUrl(); load(); });
    page.querySelector('#ed-clear').addEventListener('click', () => { form.reset(); readForm(); syncUrl(); load(); });
    page.querySelector('#ediscovery-export').addEventListener('click', () => {
      readForm(); syncUrl();
      K.download('/admin/ediscovery/export?' + K.query(state.filters));
      K.toast('Building the eDiscovery ZIP. The export is added to the audit log.', 'info');
    });

    Admin.activeReload = load;
    await load();
  };
})();
