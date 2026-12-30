/* Kaghaz DMS - documents list, upload, folders, and the document detail workspace. */
(function () {
  'use strict';

  const K = window.K;
  const Docs = {};
  window.Docs = Docs;
  let uidCounter = 0;
  const nextId = (prefix) => (prefix || 'u') + '-' + (++uidCounter);

  // ---------------------------------------------------------------------
  // Small presenters
  // ---------------------------------------------------------------------
  Docs.extGroup = function (ext) {
    const e = String(ext || '').toLowerCase();
    if (e === 'pdf') return 'pdf';
    if (e === 'docx' || e === 'doc') return 'doc';
    if (['png', 'jpg', 'jpeg', 'webp', 'gif'].includes(e)) return 'img';
    return 'other';
  };

  Docs.glyph = function (ext, small) {
    const e = String(ext || 'file').toLowerCase();
    const group = Docs.extGroup(e);
    const label = e === 'jpeg' ? 'JPG' : (e || 'FILE').toUpperCase().slice(0, 4);
    const iconName = group === 'img' ? 'scan' : group === 'doc' ? 'file' : group === 'pdf' ? 'bookmark' : 'file';
    return '<span class="file-glyph glyph-' + group + (small ? ' file-glyph-sm' : '') + '" aria-hidden="true">' + K.icon(iconName) + '<span class="glyph-ext">' + K.esc(label) + '</span></span>';
  };

  Docs.tagChips = function (tags, max) {
    const list = Array.isArray(tags) ? tags : [];
    if (!list.length) return '<span class="muted">-</span>';
    const limit = max || 3;
    return '<span class="tag-chips">' + list.slice(0, limit).map((tag) => '<span class="tag-chip">' + K.esc(tag) + '</span>').join('') + (list.length > limit ? '<span class="tag-more">+' + (list.length - limit) + '</span>' : '') + '</span>';
  };

  Docs.categoryChip = function (doc) {
    if (!doc.category_name) return '<span class="cat-chip muted"><span class="cat-dot" style="background:#cbd5e1"></span>Uncategorized</span>';
    return '<span class="cat-chip"><span class="cat-dot" style="background:' + K.esc(doc.category_color || '#4f46e5') + '"></span>' + K.esc(doc.category_name) + '</span>';
  };

  Docs.detailsText = function (details) {
    if (!details || typeof details !== 'object') return '';
    const parts = [];
    Object.keys(details).forEach((key) => {
      const value = details[key];
      if (value === null || value === undefined || value === '') return;
      let text = typeof value === 'object' ? JSON.stringify(value) : String(value);
      if (text.length > 110) text = text.slice(0, 107) + '...';
      parts.push(key.replace(/_/g, ' ') + ': ' + text);
    });
    return parts.join(' · ');
  };

  Docs.auditLine = function (log) {
    const details = Docs.detailsText(log.details);
    return '<div class="activity-item"><span class="activity-dot"></span><div class="activity-main"><div class="activity-top"><strong>' + K.esc(log.actor_name || 'System') + '</strong><span class="activity-action">' + K.esc(String(log.action || '').replace(/\./g, ' / ')) + '</span><span class="activity-time">' + K.esc(K.fmtDate(log.created_at, 'datetime')) + '</span></div>' + (details ? '<p>' + K.esc(details) + '</p>' : '') + '</div></div>';
  };

  // ---------------------------------------------------------------------
  // Documents list
  // ---------------------------------------------------------------------
  Docs.renderList = async function (page, opts) {
    const scope = opts.scope || 'mine';
    const q = opts.query || {};
    let meta;
    try { meta = await App.refreshMeta(true); } catch (err) { page.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load the workspace', err.message) + '</div>'; return; }

    const filters = {
      q: q.q || '', category: q.category || '', tag: q.tag || '', status: q.status || '', type: q.type || '',
      date_from: q.date_from || q.from || '', date_to: q.date_to || q.to || '', folder: q.folder || '',
      include_archived: q.include_archived === '1' || q.include_archived === 'true',
      sort: q.sort || 'updated', order: q.order || 'desc'
    };
    const isFolder = scope === 'folder';
    const folder = isFolder ? meta.folders.find((f) => f.id === filters.folder) : null;
    const title = isFolder ? (folder ? folder.name : 'Folder') : (opts.title || 'Documents');
    const subtitles = {
      mine: 'Your private workspace - every file here counts toward your storage limit.',
      shared: 'Documents other people shared with you. View access lets you preview and comment; edit access also lets you change details and upload versions.',
      trash: 'Deleted documents stay here until you restore them or they reach the trash retention limit. Only admins can delete forever.',
      folder: folder ? (folder.scope === 'global' ? 'Shared company folder' : 'Personal folder') + ' · ' + (folder.document_count || 0) + ' document(s)' : 'Documents filed in this folder.'
    };
    const statuses = [['', 'All statuses'], ['draft', 'Draft'], ['review', 'In review'], ['approved', 'Approved'], ['published', 'Published'], ['rejected', 'Rejected']];
    const types = meta.allowed_extensions || ['pdf', 'docx', 'png', 'jpg', 'jpeg', 'webp'];
    const categories = meta.categories || [];
    const sortOptions = [['updated|desc', 'Recently updated'], ['updated|asc', 'Least recently updated'], ['created|desc', 'Newest first'], ['created|asc', 'Oldest first'], ['title|asc', 'Title A → Z'], ['size|desc', 'Largest first'], ['expiry|asc', 'Expiry date (soonest)']];
    const sortValue = filters.sort + '|' + filters.order;
    const canUpload = scope !== 'trash';

    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">' + K.esc(App.t('nav.workspace')) + '</p><h1 class="page-title">' + K.esc(title) + '</h1><p class="page-sub">' + K.esc(subtitles[scope] || '') + '</p></div>' +
      '<div class="page-actions">' + (canUpload ? '<button type="button" class="btn btn-primary" id="docs-upload-btn">' + K.icon('upload') + K.esc(App.t('common.upload')) + '</button>' : '') + '</div></div>' +
      (scope === 'trash' ? '<div class="alert alert-info trash-info">' + K.icon('info') + '<div>Items in trash keep their encrypted files and version history. Restore them to make them active again.</div></div>' : '') +
      '<form class="card filter-card" id="docs-filters" role="search" aria-label="Filter documents">' +
        '<div class="filter-top"><div class="search-field"><span class="search-icon">' + K.icon('search') + '</span><label class="sr-only" for="f-q">Search documents</label><input id="f-q" name="q" type="search" value="' + K.esc(filters.q) + '" placeholder="Search title, tags, or text inside documents..." autocomplete="off"></div><button type="submit" class="btn btn-primary">' + K.icon('filter') + K.esc(App.t('common.apply')) + '</button><button type="button" class="btn btn-ghost" id="docs-clear">' + K.esc(App.t('common.clear')) + '</button></div>' +
        '<div class="filters-grid">' +
          '<div class="field"><label for="f-category">Category</label><select id="f-category" name="category"><option value="">All categories</option>' + categories.map((c) => '<option value="' + K.esc(c.id) + '"' + (filters.category === c.id ? ' selected' : '') + '>' + K.esc(c.name) + '</option>').join('') + '</select></div>' +
          '<div class="field"><label for="f-tag">Tag</label><input id="f-tag" name="tag" type="text" value="' + K.esc(filters.tag) + '" placeholder="e.g. contract" autocomplete="off"></div>' +
          '<div class="field"><label for="f-status">Status</label><select id="f-status" name="status">' + statuses.map(([val, label]) => '<option value="' + val + '"' + (filters.status === val ? ' selected' : '') + '>' + label + '</option>').join('') + '</select></div>' +
          '<div class="field"><label for="f-type">File type</label><select id="f-type" name="type"><option value="">All types</option>' + types.map((e) => '<option value="' + K.esc(e) + '"' + (filters.type === e ? ' selected' : '') + '>' + K.esc(e.toUpperCase()) + '</option>').join('') + '</select></div>' +
          '<div class="field"><label for="f-from">Created from</label><input id="f-from" name="date_from" type="date" value="' + K.esc(filters.date_from) + '"></div>' +
          '<div class="field"><label for="f-to">Created to</label><input id="f-to" name="date_to" type="date" value="' + K.esc(filters.date_to) + '"></div>' +
          '<div class="field"><label for="f-sort">Sort by</label><select id="f-sort" name="sort">' + sortOptions.map(([val, label]) => '<option value="' + val + '"' + (sortValue === val ? ' selected' : '') + '>' + label + '</option>').join('') + '</select></div>' +
          (scope !== 'trash' ? '<div class="field field-check"><label class="check-label"><input type="checkbox" id="f-archived" name="include_archived"' + (filters.include_archived ? ' checked' : '') + '><span>Include archived</span></label></div>' : '') +
          (isFolder && folder ? '<input type="hidden" id="f-folder" name="folder" value="' + K.esc(folder.id) + '">' : '') +
        '</div>' +
      '</form>' +
      '<div id="docs-results" aria-live="polite">' + K.skeleton(5) + '</div>';

    const resultsEl = page.querySelector('#docs-results');
    const filtersForm = page.querySelector('#docs-filters');
    const uploadBtn = page.querySelector('#docs-upload-btn');
    if (uploadBtn) uploadBtn.addEventListener('click', () => Docs.openUpload(isFolder && folder ? { folder_id: folder.id } : {}));

    const state = { scope, isFolder, meta, filters, page: 1, data: null, path: App.route.path };
    Docs.listState = state;

    const basePath = '/documents';
    const syncUrl = () => {
      const params = {};
      Object.keys(state.filters).forEach((key) => {
        let value = state.filters[key];
        if (key === 'sort' && value === 'updated') return;
        if (key === 'order' && value === 'desc') return;
        if (key === 'include_archived') { if (value) params.include_archived = '1'; return; }
        if (value !== '' && value !== undefined && value !== null) params[key] = value;
      });
      if (state.scope === 'folder') { params.scope = 'folder'; params.folder = state.filters.folder; }
      const qs = K.query(params);
      const hash = '#' + basePath + (qs ? '?' + qs : '');
      history.replaceState(null, '', location.pathname + hash);
    };

    const readForm = () => {
      const fd = new FormData(filtersForm);
      const sortRaw = String(fd.get('sort') || 'updated|desc').split('|');
      state.filters.q = String(fd.get('q') || '').trim();
      state.filters.category = String(fd.get('category') || '');
      state.filters.tag = String(fd.get('tag') || '').trim();
      state.filters.status = String(fd.get('status') || '');
      state.filters.type = String(fd.get('type') || '');
      state.filters.date_from = String(fd.get('date_from') || '');
      state.filters.date_to = String(fd.get('date_to') || '');
      state.filters.sort = sortRaw[0] || 'updated';
      state.filters.order = sortRaw[1] || 'desc';
      state.filters.include_archived = !!(filtersForm.elements.include_archived && filtersForm.elements.include_archived.checked);
    };

    const load = async (pageNum) => {
      state.page = Math.max(1, Number(pageNum) || 1);
      resultsEl.innerHTML = K.skeleton(5);
      const apiParams = Object.assign({}, state.filters, {
        scope: state.scope, page: state.page, per_page: 12, folder: state.filters.folder,
        include_archived: state.filters.include_archived ? '1' : ''
      });
      let res;
      try {
        res = await K.api('/documents?' + K.query(apiParams));
      } catch (err) {
        resultsEl.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load documents', err.message) + '</div>';
        return;
      }
      if (!page.contains(resultsEl)) return;
      state.data = res;
      renderResults(res);
    };

    const renderResults = (res) => {
      if (!res.items.length) {
        const filtered = state.filters.q || state.filters.category || state.filters.tag || state.filters.status || state.filters.type || state.filters.date_from || state.filters.date_to;
        let empty;
        if (state.scope === 'trash') empty = K.empty('trash', 'Trash is empty', 'Deleted documents will show up here.');
        else if (state.scope === 'shared') empty = K.empty('share', filtered ? 'No shared documents match these filters' : 'Nothing has been shared with you yet', filtered ? 'Try clearing one or more filters.' : 'When someone shares a document with you, it appears here with a notification.');
        else if (state.isFolder) empty = K.empty('folder', filtered ? 'No documents match these filters' : 'This folder is empty', filtered ? 'Try clearing one or more filters.' : 'Open a document and edit its details to file it here, or upload a new document into this folder.', '<button type="button" class="btn btn-primary" data-empty-upload>' + K.icon('upload') + 'Upload to this folder</button>');
        else empty = K.empty('files', filtered ? 'No documents match these filters' : 'Your workspace is ready for its first document', filtered ? 'Try a different search, or clear the filters.' : 'Upload a PDF, DOCX, or image. Kaghaz encrypts it, scans it, and starts a version history.', '<button type="button" class="btn btn-primary" data-empty-upload>' + K.icon('upload') + (filtered ? 'Upload a document' : 'Upload your first document') + '</button>');
        resultsEl.innerHTML = '<div class="card">' + empty + '</div>';
        const ub = resultsEl.querySelector('[data-empty-upload]');
        if (ub) ub.addEventListener('click', () => Docs.openUpload(state.isFolder ? { folder_id: state.filters.folder } : {}));
        return;
      }
      const start = (res.page - 1) * res.per_page + 1;
      const end = Math.min(res.total, start + res.items.length - 1);
      const head = '<div class="doc-row doc-head" aria-hidden="true"><div>Document</div><div class="col-tags">Tags</div><div class="col-category">Category</div><div>Status</div><div class="col-updated">Updated</div><div class="col-actions">Actions</div></div>';
      const selectable = res.items.filter(canBulkDelete).length;
      const rows = res.items.map((doc) => {
        const perms = doc.permissions || {};
        const badges = [];
        if (doc.archived_at) badges.push('<span class="mini-badge"><span class="mini-badge-icon">' + K.icon('archive') + '</span>Archived</span>');
        if (doc.legal_hold) badges.push('<span class="mini-badge hold"><span class="mini-badge-icon">' + K.icon('lock') + '</span>Legal hold</span>');
        if (doc.esign) badges.push('<span class="mini-badge signed"><span class="mini-badge-icon">' + K.icon('check') + '</span>Signed</span>');
        if (doc.checked_out_by) badges.push('<span class="mini-badge lock"><span class="mini-badge-icon">' + K.icon('lock') + '</span>' + (doc.checked_out_by === App.user.id ? 'Checked out by you' : 'Checked out') + '</span>');
        if (doc.deleted_at) badges.push('<span class="mini-badge deleted"><span class="mini-badge-icon">' + K.icon('trash') + '</span>In trash</span>');
        const actions = [];
        actions.push('<button type="button" class="icon-btn" data-action="open" aria-label="Open ' + K.esc(doc.title) + '" title="Open">' + K.icon('eye') + '</button>');
        actions.push('<button type="button" class="icon-btn" data-action="download" aria-label="Download ' + K.esc(doc.title) + '" title="Download">' + K.icon('download') + '</button>');
        if (doc.deleted_at) {
          if (perms.can_restore) actions.push('<button type="button" class="icon-btn icon-btn-accent" data-action="restore" aria-label="Restore ' + K.esc(doc.title) + '" title="Restore">' + K.icon('restore') + '</button>');
          if (perms.can_force_delete) actions.push('<button type="button" class="icon-btn icon-btn-danger" data-action="force" aria-label="Delete ' + K.esc(doc.title) + ' forever" title="Delete forever">' + K.icon('trash') + '</button>');
        } else if (perms.can_delete) {
          actions.push('<button type="button" class="icon-btn icon-btn-danger" data-action="delete" aria-label="Move ' + K.esc(doc.title) + ' to trash" title="Move to trash">' + K.icon('trash') + '</button>');
        }
        return '<div class="doc-row" data-id="' + K.esc(doc.id) + '">' +
          '<div class="doc-cell doc-primary">' + (canBulkDelete(doc) ? '<input type="checkbox" class="doc-check" data-select aria-label="Select ' + K.esc(doc.title) + '">' : (selectable ? '<span class="doc-check" aria-hidden="true"></span>' : '')) + Docs.glyph(doc.extension) +
            '<div class="doc-primary-text"><button type="button" class="doc-title-btn" data-action="open">' + K.esc(doc.title) + '</button>' +
              '<div class="doc-meta"><span>' + K.esc(doc.extension.toUpperCase()) + '</span><span>' + K.fmtBytes(doc.size) + '</span><span>v' + doc.current_version + '</span>' + (state.scope === 'mine' || state.isFolder ? '' : '<span>' + K.esc(doc.owner_name) + '</span>') + '<span>' + K.esc(K.timeAgo(doc.updated_at)) + '</span></div>' +
              (doc.category_name || (doc.tags && doc.tags.length) ? '<div class="doc-mobile-meta">' + Docs.categoryChip(doc) + Docs.tagChips(doc.tags, 2) + '</div>' : '') +
            '</div>' +
          '</div>' +
          '<div class="doc-cell col-tags">' + Docs.tagChips(doc.tags, 2) + '</div>' +
          '<div class="doc-cell col-category">' + Docs.categoryChip(doc) + '</div>' +
          '<div class="doc-cell doc-status"><span class="pill-row">' + K.statusPill(doc.status) + badges.join('') + '</span></div>' +
          '<div class="doc-cell col-updated"><span title="' + K.esc(K.fmtDate(doc.updated_at, 'datetime')) + '">' + K.esc(K.timeAgo(doc.updated_at)) + '</span></div>' +
          '<div class="doc-cell col-actions doc-actions">' + actions.join('') + '</div>' +
        '</div>';
      }).join('');
      const pager = res.pages > 1 ? '<div class="pagination"><button type="button" class="btn btn-secondary btn-sm" data-page="' + (res.page - 1) + '"' + (res.page <= 1 ? ' disabled' : '') + '>' + K.icon('chevronLeft') + 'Previous</button><span>Page <strong>' + res.page + '</strong> of ' + res.pages + '</span><button type="button" class="btn btn-secondary btn-sm" data-page="' + (res.page + 1) + '"' + (res.page >= res.pages ? ' disabled' : '') + '>Next' + K.icon('chevronRight') + '</button></div>' : '';
      const bulkBar = selectable ? '<div class="card bulk-bar"><label class="check-label"><input type="checkbox" data-select-all><span>Select all on this page</span></label><span class="bulk-count" data-bulk-count>0 selected</span>' + (state.scope === 'trash' ? '<button type="button" class="btn btn-secondary btn-sm" data-bulk-restore disabled>' + K.icon('restore') + 'Restore selected</button>' : '<select data-bulk-move aria-label="Move selected to folder" disabled><option value="">Move to folder...</option><option value="none">No folder</option>' + (state.meta.folders || []).map((f) => '<option value="' + K.esc(f.id) + '">' + K.esc(f.name) + '</option>').join('') + '</select>') + (state.scope !== 'trash' || res.items.some((d) => (d.permissions || {}).can_force_delete) ? '<button type="button" class="btn btn-danger-ghost btn-sm" data-bulk-delete disabled>' + K.icon('trash') + (state.scope === 'trash' ? 'Delete selected forever' : 'Delete selected') + '</button>' : '') + '</div>' : '';
      resultsEl.innerHTML = '<div class="list-summary"><span>Showing <strong>' + start + '-' + end + '</strong> of <strong>' + res.total + '</strong> document' + (res.total === 1 ? '' : 's') + '</span><span class="list-summary-note">' + K.icon('search') + 'Search covers titles, tags, descriptions, and extracted document text.</span></div>' +
        bulkBar + '<div class="card doc-list">' + head + rows + '</div>' + pager;
    };

    // Which documents the current user may delete from this list.
    const canBulkDelete = (doc) => {
      const perms = doc.permissions || {};
      if (doc.legal_hold) return false;
      return doc.deleted_at ? !!(perms.can_force_delete || perms.can_restore) : !!perms.can_delete;
    };

    const selectedIds = () => Array.from(resultsEl.querySelectorAll('[data-select]:checked')).map((box) => box.closest('.doc-row').dataset.id);

    const syncSelection = () => {
      const boxes = Array.from(resultsEl.querySelectorAll('[data-select]'));
      const count = boxes.filter((box) => box.checked).length;
      boxes.forEach((box) => box.closest('.doc-row').classList.toggle('selected', box.checked));
      const all = resultsEl.querySelector('[data-select-all]');
      if (!all) return;
      all.checked = count > 0 && count === boxes.length;
      all.indeterminate = count > 0 && count < boxes.length;
      resultsEl.querySelector('[data-bulk-count]').textContent = count + ' selected';
      resultsEl.querySelectorAll('[data-bulk-delete], [data-bulk-restore], [data-bulk-move]').forEach((el) => { el.disabled = !count; });
    };

    const bulkDelete = async (button) => {
      const ids = selectedIds();
      if (!ids.length) return;
      const forever = state.scope === 'trash';
      const label = ids.length + ' document' + (ids.length === 1 ? '' : 's');
      const ok = await K.confirm({
        title: forever ? 'Delete ' + label + ' forever?' : 'Move ' + label + ' to trash?',
        message: forever ? 'The selected documents and all their encrypted versions will be permanently removed. This cannot be undone.' : 'You can restore them later from trash.',
        confirmLabel: forever ? 'Delete forever' : 'Move to trash',
        danger: true
      });
      if (!ok) return;
      button.disabled = true;
      let done = 0;
      const errors = [];
      // One request at a time, so parallel writes cannot collide in the data store.
      for (const id of ids) {
        try {
          if (forever) await K.api('/documents/' + id + '/force', { method: 'DELETE' });
          else await K.api('/documents/' + id, { method: 'DELETE', body: { reason: 'Moved to trash by bulk delete' } });
          done += 1;
        } catch (err) { errors.push(err.message); }
      }
      if (errors.length) K.toast(done + ' deleted, ' + errors.length + ' failed: ' + errors[0], 'error');
      else K.toast(done + ' document' + (done === 1 ? '' : 's') + (forever ? ' permanently deleted.' : ' moved to trash.'));
      await App.refreshMeta(true);
      await load(state.page);
      // If the last page was emptied, step back to the new last page.
      if (state.data && !state.data.items.length && state.page > 1) await load(state.data.pages || 1);
      App.softRefresh();
    };

    // Restore or move every selected document, one request at a time.
    const bulkRun = async (request, doneText) => {
      const ids = selectedIds();
      let done = 0;
      const errors = [];
      for (const id of ids) {
        try { await request(id); done += 1; } catch (err) { errors.push(err.message); }
      }
      if (errors.length) K.toast(done + ' ' + doneText + ', ' + errors.length + ' failed: ' + errors[0], 'error');
      else K.toast(done + ' ' + doneText + '.');
      await App.refreshMeta(true);
      await load(state.page);
      if (state.data && !state.data.items.length && state.page > 1) await load(state.data.pages || 1);
      App.softRefresh();
    };

    resultsEl.addEventListener('change', (e) => {
      if (e.target.matches('[data-bulk-move]') && e.target.value) {
        const folderId = e.target.value === 'none' ? '' : e.target.value;
        e.target.disabled = true;
        bulkRun((id) => K.api('/documents/' + id, { method: 'PUT', body: { folder_id: folderId } }), 'moved');
        return;
      }
      if (e.target.matches('[data-select-all]')) resultsEl.querySelectorAll('[data-select]').forEach((box) => { box.checked = e.target.checked; });
      if (e.target.matches('[data-select-all], [data-select]')) syncSelection();
    });

    resultsEl.addEventListener('click', async (e) => {
      const bulkBtn = e.target.closest('[data-bulk-delete]');
      if (bulkBtn) { await bulkDelete(bulkBtn); return; }
      const restoreBtn = e.target.closest('[data-bulk-restore]');
      if (restoreBtn) { restoreBtn.disabled = true; await bulkRun((id) => K.api('/documents/' + id + '/restore', { method: 'POST' }), 'restored'); return; }
      const pageBtn = e.target.closest('[data-page]');
      if (pageBtn) {
        if (pageBtn.disabled) return;
        await load(Number(pageBtn.dataset.page));
        const target = page.querySelector('#docs-results');
        if (target) target.scrollIntoView({ behavior: 'smooth', block: 'start' });
        return;
      }
      const btn = e.target.closest('[data-action]');
      if (!btn) return;
      const row = btn.closest('.doc-row');
      if (!row) return;
      const id = row.dataset.id;
      const doc = state.data && state.data.items.find((d) => d.id === id);
      const action = btn.dataset.action;
      if (action === 'open') { Docs.openDetail(id); return; }
      if (action === 'download') { K.download('/documents/' + id + '/download'); return; }
      if (action === 'delete') {
        if (!(await K.confirm({ title: 'Move to trash?', message: '"' + doc.title + '" will move to trash. You can restore it later.\nDocuments under legal hold cannot be deleted.', confirmLabel: 'Move to trash', danger: true }))) return;
        try { await K.api('/documents/' + id, { method: 'DELETE', body: { reason: 'Moved to trash from list' } }); K.toast('Moved to trash.'); await App.refreshMeta(true); await load(state.page); App.softRefresh(); }
        catch (err) { K.toast(err.message, 'error'); }
        return;
      }
      if (action === 'restore') {
        try { await K.api('/documents/' + id + '/restore', { method: 'POST' }); K.toast('Document restored.'); await App.refreshMeta(true); await load(state.page); App.softRefresh(); }
        catch (err) { K.toast(err.message, 'error'); }
        return;
      }
      if (action === 'force') {
        if (!(await K.confirm({ title: 'Delete forever?', message: '"' + doc.title + '" and all its encrypted versions will be permanently removed. This cannot be undone.', confirmLabel: 'Delete forever', danger: true }))) return;
        try { await K.api('/documents/' + id + '/force', { method: 'DELETE' }); K.toast('Document permanently deleted.'); await App.refreshMeta(true); await load(state.page); App.softRefresh(); }
        catch (err) { K.toast(err.message, 'error'); }
        return;
      }
    });

    filtersForm.addEventListener('submit', (e) => { e.preventDefault(); readForm(); syncUrl(); load(1); });
    page.querySelector('#docs-clear').addEventListener('click', () => {
      filtersForm.querySelectorAll('input[type="text"], input[type="search"], input[type="date"]').forEach((input) => { input.value = ''; });
      filtersForm.querySelectorAll('select').forEach((sel) => { if (sel.name === 'sort') sel.value = 'updated|desc'; else sel.selectedIndex = 0; });
      const arch = filtersForm.elements.include_archived;
      if (arch) arch.checked = false;
      readForm();
      if (!state.isFolder) state.filters.folder = '';
      syncUrl(); load(1);
    });

    Docs.activeReload = () => load(state.page);
    await load(Number(q.page) || 1);
  };

  // ---------------------------------------------------------------------
  // Upload
  // ---------------------------------------------------------------------
  Docs.openUpload = async function (preset) {
    const pre = preset || {};
    let meta;
    try { meta = await App.refreshMeta(true); } catch (err) { K.toast(err.message, 'error'); return; }
    const cats = meta.categories || [];
    const folders = meta.folders || [];
    const allowed = meta.allowed_extensions || ['pdf', 'docx', 'png', 'jpg', 'jpeg', 'webp'];
    const accept = allowed.map((e) => '.' + e).join(',');
    const noneSelected = !pre.category_id;
    const body =
      '<form id="upload-form" class="form-grid upload-form" novalidate enctype="multipart/form-data">' +
        '<label class="dropzone" id="upload-drop" for="up-file">' +
          '<input id="up-file" name="file" type="file" class="sr-only" accept="' + K.esc(accept) + '" required>' +
          '<span class="dropzone-icon">' + K.icon('uploadCloud') + '</span>' +
          '<span class="dropzone-title">Choose a file or drop it here</span>' +
          '<span class="dropzone-hint">' + K.esc(allowed.map((e) => e.toUpperCase()).join(' · ')) + ' · up to ' + K.esc(meta.max_file_size_mb) + ' MB · encrypted with AES-256-GCM</span>' +
          '<span class="dropzone-file" id="up-file-name" hidden></span>' +
        '</label>' +
        '<div class="form-grid two">' +
          '<div class="field"><label for="up-title">Title</label><input id="up-title" name="title" type="text" maxlength="180" placeholder="Auto-filled from the file name"></div>' +
          '<div class="field"><label for="up-tags">Tags</label><input id="up-tags" name="tags" type="text" placeholder="contract, hr, signed" autocomplete="off"><span class="field-hint">Separate tags with commas. Empty tags are filled from keywords.</span></div>' +
        '</div>' +
        '<div class="form-grid two">' +
          '<div class="field"><label for="up-category">Category</label><select id="up-category" name="category_id"><option value="">Auto-detect from content</option>' + cats.map((c) => '<option value="' + K.esc(c.id) + '"' + (pre.category_id === c.id ? ' selected' : '') + '>' + K.esc(c.name) + '</option>').join('') + '</select><span class="field-hint">' + (cats.length ? 'Leave on auto-detect to let keywords pick a category.' : 'No categories exist yet. An admin can add them.') + '</span></div>' +
          '<div class="field"><label for="up-folder">Folder <span class="label-optional">optional</span></label><select id="up-folder" name="folder_id"><option value="">No folder</option>' + folders.map((f) => '<option value="' + K.esc(f.id) + '"' + (pre.folder_id === f.id ? ' selected' : '') + '>' + K.esc(f.name) + (f.scope === 'global' ? ' · Shared' : '') + '</option>').join('') + '</select></div>' +
        '</div>' +
        '<div class="form-grid two">' +
          '<div class="field"><label for="up-expiry">Expiry date <span class="label-optional">optional</span></label><input id="up-expiry" name="expiry_date" type="date"><span class="field-hint">You and the approvers get a reminder before this date.</span></div>' +
          '<div class="field field-check"><label class="check-label"><input type="checkbox" id="up-autotag" name="auto_tag" value="1" checked><span>Add keyword tags automatically</span></label><span class="field-hint">Keywords come from the title and extracted text.</span></div>' +
        '</div>' +
        '<div class="field"><label for="up-description">Description <span class="label-optional">optional</span></label><textarea id="up-description" name="description" rows="2" maxlength="2000" placeholder="What is this document, and why does it matter?"></textarea></div>' +
        '<div class="form-error-box" hidden></div>' +
        '<div class="modal-actions"><button type="button" class="btn btn-secondary" data-upload-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-primary">' + K.icon('lock') + 'Upload and encrypt</button></div>' +
      '</form>';
    const modal = K.modal({ title: App.t('common.upload'), subtitle: 'New documents start as drafts. Submit for review when ready.', size: 'lg', body });
    const form = modal.body.querySelector('#upload-form');
    const fileInput = modal.body.querySelector('#up-file');
    const drop = modal.body.querySelector('#upload-drop');
    const fileName = modal.body.querySelector('#up-file-name');
    const titleInput = modal.body.querySelector('#up-title');
    const errBox = form.querySelector('.form-error-box');
    modal.body.querySelector('[data-upload-cancel]').addEventListener('click', modal.close);

    const showFile = () => {
      const file = fileInput.files && fileInput.files[0];
      if (!file) { fileName.hidden = true; drop.classList.remove('has-file'); return; }
      fileName.hidden = false;
      fileName.innerHTML = K.icon('file') + '<span>' + K.esc(file.name) + ' · ' + K.fmtBytes(file.size) + '</span>';
      drop.classList.add('has-file');
      if (!titleInput.value.trim()) titleInput.value = file.name.replace(/\.[^.]+$/, '').replace(/[_-]+/g, ' ').replace(/\s+/g, ' ').trim();
    };
    fileInput.addEventListener('change', showFile);
    ['dragenter', 'dragover'].forEach((ev) => drop.addEventListener(ev, (e) => { e.preventDefault(); drop.classList.add('dragging'); }));
    ['dragleave', 'dragend'].forEach((ev) => drop.addEventListener(ev, () => drop.classList.remove('dragging')));
    drop.addEventListener('drop', (e) => {
      e.preventDefault(); drop.classList.remove('dragging');
      if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length) {
        try { fileInput.files = e.dataTransfer.files; showFile(); } catch (err) { K.toast('Drop is not supported in this browser. Use the file picker.', 'error'); }
      }
    });

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      errBox.hidden = true;
      if (!fileInput.files || !fileInput.files[0]) { errBox.hidden = false; errBox.innerHTML = K.formError('Choose a file to upload.'); return; }
      const fd = new FormData(form);
      fd.set('auto_tag', form.elements.auto_tag.checked ? '1' : '0');
      const btn = form.querySelector('button[type="submit"]');
      btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Encrypting and uploading...';
      try {
        const res = await K.api('/documents', { method: 'POST', formData: fd });
        modal.close();
        K.toast('Document encrypted and uploaded as a draft.');
        await App.refreshMeta(true);
        App.softRefresh();
        Docs.openDetail(res.data.document.id);
      } catch (err) {
        btn.disabled = false; btn.innerHTML = K.icon('lock') + 'Upload and encrypt';
        errBox.hidden = false; errBox.innerHTML = K.formError(err.message + (err.details && err.details.duplicate_of ? ' Open that document instead.' : '')); errBox.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
      }
    });
  };

  // ---------------------------------------------------------------------
  // Folders
  // ---------------------------------------------------------------------
  Docs.renderFolders = async function (page) {
    let res, meta;
    page.innerHTML = '<div class="page-head"><div><p class="eyebrow">' + K.esc(App.t('nav.workspace')) + '</p><h1 class="page-title">Folders</h1><p class="page-sub">Keep related documents together. Shared folders are visible to everyone; personal folders are only yours.</p></div></div><div id="folders-body">' + K.skeleton(4) + '</div>';
    try {
      [res, meta] = await Promise.all([K.api('/folders'), App.refreshMeta(true)]);
    } catch (err) {
      page.querySelector('#folders-body').innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load folders', err.message) + '</div>'; return;
    }
    if (App.route.path !== '/folders') return;
    const isAdmin = App.user.role === 'admin';
    const body = page.querySelector('#folders-body');
    const head = '<div class="page-head-actions"><button type="button" class="btn btn-primary" id="new-folder-btn">' + K.icon('plus') + 'New folder</button></div>';
    page.querySelector('.page-head').insertAdjacentHTML('beforeend', head);
    page.querySelector('#new-folder-btn').addEventListener('click', () => Docs.openFolderModal(null));

    const cardHtml = (f, canManage) => {
      const count = Number(f.document_count || 0);
      return '<div class="folder-card" style="--folder-color:' + K.esc(f.color || '#4f46e5') + '">' +
        '<button type="button" class="folder-open" data-open-folder="' + K.esc(f.id) + '" aria-label="Open folder ' + K.esc(f.name) + '">' +
          '<span class="folder-illustration">' + K.icon('folder') + '</span>' +
          '<span class="folder-info"><strong>' + K.esc(f.name) + '</strong><span>' + count + ' document' + (count === 1 ? '' : 's') + ' · ' + (f.scope === 'global' ? 'Shared' : 'Personal') + '</span></span>' +
          '<span class="folder-arrow">' + K.icon('arrowRight') + '</span>' +
        '</button>' +
        (canManage ? '<div class="folder-actions"><button type="button" class="icon-btn icon-btn-sm" data-edit-folder="' + K.esc(f.id) + '" aria-label="Edit folder ' + K.esc(f.name) + '" title="Edit folder">' + K.icon('edit') + '</button><button type="button" class="icon-btn icon-btn-sm icon-btn-danger" data-delete-folder="' + K.esc(f.id) + '" aria-label="Delete folder ' + K.esc(f.name) + '" title="Delete folder">' + K.icon('trash') + '</button></div>' : '') +
      '</div>';
    };
    const shared = res.items.filter((f) => f.scope === 'global');
    const personal = res.items.filter((f) => f.scope !== 'global');
    body.innerHTML =
      '<section class="folder-section"><div class="section-head"><h2>Shared folders</h2><span class="section-count">' + shared.length + '</span></div>' +
        (shared.length ? '<div class="folder-grid">' + shared.map((f) => cardHtml(f, isAdmin)).join('') + '</div>' : '<div class="card">' + K.empty('folder', 'No shared folders yet', isAdmin ? 'Create a shared folder so everyone can file documents in the same place.' : 'An admin can create shared folders for the whole workspace.') + '</div>') + '</section>' +
      '<section class="folder-section"><div class="section-head"><h2>My folders</h2><span class="section-count">' + personal.length + '</span></div>' +
        (personal.length ? '<div class="folder-grid">' + personal.map((f) => cardHtml(f, true)).join('') + '</div>' : '<div class="card">' + K.empty('folder', 'No personal folders yet', 'Create a folder for contracts, IDs, finance, or any group that helps you find things faster.', '<button type="button" class="btn btn-primary" data-new-folder-inline>' + K.icon('plus') + 'Create a folder</button>') + '</div>') + '</section>';

    body.addEventListener('click', async (e) => {
      const open = e.target.closest('[data-open-folder]');
      if (open) { App.navigate('/documents?scope=folder&folder=' + encodeURIComponent(open.dataset.openFolder)); return; }
      const edit = e.target.closest('[data-edit-folder]');
      if (edit) { Docs.openFolderModal(res.items.find((f) => f.id === edit.dataset.editFolder)); return; }
      const del = e.target.closest('[data-delete-folder]');
      if (del) {
        const folder = res.items.find((f) => f.id === del.dataset.deleteFolder);
        if (folder) Docs.deleteFolder(folder);
        return;
      }
      const inline = e.target.closest('[data-new-folder-inline]');
      if (inline) Docs.openFolderModal(null);
    });
  };

  Docs.openFolderModal = async function (folder, onSaved, presetScope) {
    let meta;
    try { meta = await App.refreshMeta(true); } catch (err) { K.toast(err.message, 'error'); return; }
    const isAdmin = App.user.role === 'admin';
    const editing = !!folder;
    const isGlobal = editing && (folder.scope || folder.scope === 'global') && folder.scope === 'global';
    const color = editing ? (folder.color || '#4f46e5') : '#4f46e5';
    const body =
      '<form id="folder-form" class="form-grid" novalidate>' +
        '<div class="field"><label for="folder-name">Folder name</label><input id="folder-name" name="name" type="text" maxlength="60" required autofocus placeholder="e.g. Board minutes" value="' + K.esc(editing ? folder.name : '') + '"></div>' +
        '<div class="form-grid two"><div class="field"><label for="folder-color">Colour</label><input id="folder-color" name="color" type="color" value="' + K.esc(color) + '"></div>' +
        (isAdmin && !editing ? '<div class="field"><label for="folder-scope">Who can see it?</label><select id="folder-scope" name="scope"><option value="personal">Personal folder (only me)</option><option value="global"' + (presetScope === 'global' ? ' selected' : '') + '>Shared folder (everyone)</option></select></div>' : '<div class="field"><label>Visibility</label><div class="static-field">' + (isGlobal ? 'Shared folder - visible to everyone' : 'Personal folder - only you') + '</div></div>') + '</div>' +
        '<div class="form-error-box" hidden></div>' +
        '<div class="modal-actions"><button type="button" class="btn btn-secondary" data-folder-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-primary">' + K.icon('check') + (editing ? 'Save folder' : 'Create folder') + '</button></div>' +
      '</form>';
    const modal = K.modal({ title: editing ? 'Edit folder' : 'New folder', subtitle: editing ? 'Rename it or give it a new colour.' : 'Folders keep related documents together.', size: 'sm', body });
    const form = modal.body.querySelector('#folder-form');
    modal.body.querySelector('[data-folder-cancel]').addEventListener('click', modal.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const payload = { name: form.elements.name.value.trim(), color: form.elements.color.value };
      if (isAdmin && !editing) payload.scope = form.elements.scope.value;
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true;
        if (editing) await K.api('/folders/' + folder.id, { method: 'PUT', body: payload });
        else await K.api('/folders', { method: 'POST', body: payload });
        modal.close();
        K.toast(editing ? 'Folder updated.' : 'Folder created.');
        await App.refreshMeta(true);
        if (typeof onSaved === 'function') onSaved(); else App.softRefresh();
      } catch (err) {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = false;
        errBox.hidden = false; errBox.innerHTML = K.formError(err.message);
      }
    });
  };

  Docs.deleteFolder = async function (folder, onDone) {
    if (!(await K.confirm({ title: 'Delete folder?', message: 'Delete "' + folder.name + '"? Documents in it are not deleted; they move to No folder.', confirmLabel: 'Delete folder', danger: true }))) return;
    try {
      const res = await K.api('/folders/' + folder.id, { method: 'DELETE' });
      K.toast(res.message || 'Folder deleted.');
      await App.refreshMeta(true);
      if (typeof onDone === 'function') onDone(); else App.softRefresh();
    } catch (err) { K.toast(err.message, 'error'); }
  };

  // ---------------------------------------------------------------------
  // Document detail workspace
  // ---------------------------------------------------------------------
  Docs.openDetail = async function (id) {
    const modal = K.modal({ title: 'Document', subtitle: 'Loading...', size: 'xl', body: '<div class="modal-inner-pad">' + K.loadingHtml('Opening secure preview...') + '</div>' });
    modal.body.classList.add('doc-modal-body');
    const state = { id, data: null, tab: 'preview', versionId: null, summary: null, ask: null, compare: null, compareFrom: null, compareTo: null };
    Docs.detailState = state;

    modal.body.addEventListener('click', (e) => {
      const tabBtn = e.target.closest('[data-tab]');
      if (tabBtn) { state.tab = tabBtn.dataset.tab; Docs.renderDetail(modal, state); return; }
      const act = e.target.closest('[data-action]');
      if (act && !act.disabled) Docs.handleAction(modal, state, act.dataset.action, act);
    });
    modal.body.addEventListener('submit', (e) => {
      const form = e.target.closest('[data-dform]');
      if (form) { e.preventDefault(); Docs.handleForm(modal, state, form); }
    });
    modal.body.addEventListener('change', (e) => {
      if (e.target.id === 'replace-file-input' && e.target.files && e.target.files[0]) {
        const file = e.target.files[0]; e.target.value = ''; Docs.openReplace(modal, state, file);
      } else if (e.target.matches('[data-compare-from]')) { state.compareFrom = e.target.value; }
      else if (e.target.matches('[data-compare-to]')) { state.compareTo = e.target.value; }
    });

    try {
      const res = await K.api('/documents/' + id);
      if (!modal._open) return;
      state.data = res.data;
      Docs.renderDetail(modal, state);
    } catch (err) {
      modal.body.innerHTML = '<div class="modal-inner-pad">' + K.empty('alert', 'Could not open this document', err.message, '<button type="button" class="btn btn-secondary" onclick="K._modals[K._modals.length-1].close()">Close</button>') + '</div>';
    }
  };

  Docs.setTitleFromState = function (modal, state) {
    const d = state.data.document;
    modal.setTitle(d.title, [d.category_name || 'Uncategorized', d.extension.toUpperCase(), 'v' + d.current_version].join(' · '));
  };

  Docs.renderDetail = function (modal, state) {
    const data = state.data;
    const d = data.document;
    const p = data.permissions;
    Docs.setTitleFromState(modal, state);
    if (state.tab === 'activity' && !p.can_view_activity) state.tab = 'preview';
    const tabs = [['preview', 'Preview', 'eye'], ['text', 'Text & AI', 'sparkles'], ['versions', 'Versions', 'history'], ['comments', 'Comments', 'message']];
    if (p.can_view_activity) tabs.push(['activity', 'Activity', 'activity']);
    const tabHtml = tabs.map(([key, label, icon]) => {
      let count = '';
      if (key === 'versions') count = '<span class="tab-count">' + data.versions.length + '</span>';
      if (key === 'comments') count = '<span class="tab-count">' + data.comments.length + '</span>';
      return '<button type="button" role="tab" class="tab-btn' + (state.tab === key ? ' active' : '') + '" data-tab="' + key + '" aria-selected="' + (state.tab === key ? 'true' : 'false') + '">' + K.icon(icon) + '<span>' + label + '</span>' + count + '</button>';
    }).join('');
    const tabPanels = { preview: Docs.previewHtml, text: Docs.textHtml, versions: Docs.versionsHtml, comments: Docs.commentsHtml, activity: Docs.activityHtml };
    const content = (tabPanels[state.tab] || Docs.previewHtml)(state);
    const topBadges = [K.statusPill(d.status)];
    if (d.category_name) topBadges.push(Docs.categoryChip(d));
    if (d.archived_at) topBadges.push('<span class="mini-badge"><span class="mini-badge-icon">' + K.icon('archive') + '</span>Archived</span>');
    if (d.legal_hold) topBadges.push('<span class="mini-badge hold"><span class="mini-badge-icon">' + K.icon('lock') + '</span>Legal hold</span>');
    if (d.esign) topBadges.push('<span class="mini-badge signed"><span class="mini-badge-icon">' + K.icon('check') + '</span>Signed</span>');
    if (d.deleted_at) topBadges.push('<span class="mini-badge deleted"><span class="mini-badge-icon">' + K.icon('trash') + '</span>In trash</span>');
    if (d.checked_out_by) topBadges.push('<span class="mini-badge lock"><span class="mini-badge-icon">' + K.icon('lock') + '</span>' + (p.checked_out_by_me ? 'Checked out by you' : 'Checked out by ' + K.esc(d.checked_out_by_name || 'someone')) + '</span>');

    if (K.PdfViewer) K.PdfViewer.prune();
    modal.body.innerHTML =
      '<div class="doc-detail">' +
        '<div class="doc-main-col">' +
          '<div class="doc-overview">' +
            '<div class="doc-badges">' + topBadges.join('') + '</div>' +
            (d.description ? '<p class="doc-description">' + K.esc(d.description) + '</p>' : '') +
            '<div class="doc-tag-row">' + (d.tags.length ? d.tags.map((tag) => '<span class="tag-chip">' + K.esc(tag) + '</span>').join('') : '<span class="muted small">No tags yet - edit the details to add some.</span>') + '</div>' +
            '<div class="doc-meta-line"><span>' + Docs.glyph(d.extension, true) + K.esc(d.original_name) + '</span><span>' + K.fmtBytes(d.size) + '</span><span>Owner: ' + K.esc(d.owner_name) + '</span><span>Updated ' + K.esc(K.timeAgo(d.updated_at)) + '</span></div>' +
          '</div>' +
          '<div class="tabs" role="tablist" aria-label="Document sections">' + tabHtml + '</div>' +
          '<div class="tab-panel" role="tabpanel">' + content + '</div>' +
        '</div>' +
        '<aside class="doc-side-col" aria-label="Document actions">' + Docs.sideHtml(state) + '</aside>' +
      '</div>';
    if (K.PdfViewer) K.PdfViewer.mountAll(modal.body);
  };

  Docs.previewHtml = function (state) {
    const data = state.data, d = data.document, p = data.permissions;
    const versions = data.versions || [];
    const version = versions.find((v) => v.id === state.versionId) || versions.find((v) => v.version_no === d.current_version) || versions[0];
    if (!version) return '<div class="alert alert-info">' + K.icon('info') + '<div>No previewable version exists for this document.</div></div>';
    const ext = String(version.extension || d.extension || '').toLowerCase();
    const isImage = ['png', 'jpg', 'jpeg', 'webp'].includes(ext);
    const isPdf = ext === 'pdf';
    const base = (window.__KAGHAZ__ && window.__KAGHAZ__.base) || '';
    const url = base + '/api/documents/' + encodeURIComponent(d.id) + '/preview?version=' + encodeURIComponent(version.id) + '&t=' + Date.now();
    // PDFs are drawn with pdf.js (K.PdfViewer) because mobile browsers cannot show a PDF inside an <iframe>.
    const stage = isImage
      ? '<div class="preview-image-wrap"><img class="preview-image" src="' + url + '" alt="Preview of ' + K.esc(d.title) + '" loading="lazy"></div>'
      : isPdf
        ? '<div class="pdf-viewer" data-pdf-url="' + K.esc(url) + '" aria-label="PDF preview of ' + K.esc(d.title) + '"></div>'
        : '<iframe class="preview-frame preview-text-frame" src="' + url + '" title="Preview of ' + K.esc(d.title) + '" loading="lazy"></iframe>';
    const watermark = p.is_owner ? '' : '<div class="preview-watermark" aria-hidden="true">Shared preview · ' + K.esc(App.user.email) + '</div>';
    const isCurrent = version.version_no === d.current_version;
    const ocrNote = !isPdf && !isImage ? '<p class="preview-help">' + K.icon('info') + ' Word and text files open here as extracted text. Use Download to open the original formatting.</p>'
      : (isImage && d.ocr_status === 'unavailable' ? '<div class="alert alert-info">' + K.icon('scan') + '<div><strong>OCR is not available on this server.</strong> Install Tesseract so Kaghaz can read text inside scans. Search and Q&amp;A will not include the image text until OCR runs on a new version.</div></div>' : '');
    return '<div class="preview-shell">' +
      '<div class="preview-toolbar"><div><span class="preview-version">Version ' + version.version_no + (isCurrent ? ' · current' : ' · older version') + '</span><span class="preview-file">' + K.esc(version.original_name) + ' · ' + K.fmtBytes(version.size) + '</span></div>' +
        '<div class="preview-toolbar-actions">' + (state.versionId ? '<button type="button" class="btn btn-ghost btn-sm" data-action="preview-current">Back to current version</button>' : '') + '<button type="button" class="btn btn-secondary btn-sm" data-action="download">' + K.icon('download') + 'Download</button></div></div>' +
      '<div class="preview-stage' + (isPdf ? ' preview-stage-pdf' : '') + '">' + stage + watermark + '</div>' +
      (d.deleted_at ? '<div class="alert alert-info">' + K.icon('info') + '<div>This document is in trash. Restore it to edit, share, or submit it.</div></div>' : '') +
      ocrNote +
      '<p class="preview-help">' + K.icon('shield') + ' Decrypted only for this preview. Previews and downloads are written to the audit trail.</p>' +
    '</div>';
  };

  Docs.textHtml = function (state) {
    const data = state.data, d = data.document, p = data.permissions;
    const summary = state.summary;
    const ask = state.ask;
    const sensitive = d.sensitive_flags || [];
    const words = d.ocr_text ? (d.ocr_text.match(/[\p{L}\p{N}]+/gu) || []).length : 0;
    const summaryHtml = summary
      ? '<div class="ai-result"><p class="summary-text">' + K.esc(summary.summary) + '</p><div class="ai-meta"><span class="meta-pill">' + K.esc(String(summary.mode || 'local').replace(/-/g, ' ')) + '</span><span class="meta-pill">' + (Number(summary.word_count) || 0) + ' words</span><span class="meta-pill">OCR: ' + K.esc(summary.ocr_status || 'unavailable') + '</span></div>' + ((summary.keywords || []).length ? '<div class="keyword-row">' + summary.keywords.map((w) => '<span class="tag-chip">' + K.esc(w) + '</span>').join('') + '</div>' : '') + '</div>'
      : '<p class="muted">Create a short extractive summary from the first sentences and most useful keywords. This runs locally - no document text leaves your server.</p>';
    const askHtml = ask
      ? '<div class="ai-result ask-result"><p class="ask-question">' + K.icon('message') + '<span>' + K.esc(ask.question) + '</span></p><p class="ask-answer">' + K.esc(ask.answer) + '</p><span class="meta-pill">Local extractive Q&amp;A - finds the best matching sentences, not a generative answer.</span></div>'
      : '';
    const flagsHtml = sensitive.length
      ? '<div class="sensitive-box"><div class="sensitive-head">' + K.icon('alert') + '<strong>Possible sensitive data found</strong></div><p>Patterns detected in the extracted text: ' + sensitive.map((f) => '<span class="flag-chip">' + K.esc(f) + '</span>').join(' ') + '. Review before sharing or exporting.</p></div>'
      : '<div class="sensitive-box clean"><div class="sensitive-head">' + K.icon('shield') + '<strong>No sensitive patterns found</strong></div><p>Kaghaz checks extracted text for CNIC numbers, payment-card numbers (Luhn), passport numbers, and email addresses.</p></div>';
    return '<div class="ai-grid">' +
      '<section class="ai-card"><div class="ai-card-head"><div class="ai-title"><span class="section-icon">' + K.icon('sparkles') + '</span><div><h3>Smart summary</h3><p>A quick gist of the document content.</p></div></div><button type="button" class="btn btn-secondary btn-sm" data-action="summary">' + K.icon(summary ? 'refresh' : 'sparkles') + (summary ? 'Refresh' : 'Generate summary') + '</button></div>' + summaryHtml + '</section>' +
      '<section class="ai-card"><div class="ai-card-head"><div class="ai-title"><span class="section-icon">' + K.icon('message') + '</span><div><h3>Ask this document</h3><p>Ask a question and get matching passages from the extracted text.</p></div></div></div>' +
        (p.can_comment ? '<form class="ask-form" data-dform="ask"><label class="sr-only" for="ask-input">Ask a question about this document</label><input id="ask-input" name="question" type="text" maxlength="500" placeholder="e.g. When does the contract renew?" autocomplete="off" required value="' + K.esc(ask ? ask.question : '') + '"><button type="submit" class="btn btn-primary">' + K.icon('sparkles') + 'Ask</button></form>' : '<p class="muted">Q&amp;A is available to people who can view this document.</p>') + askHtml + '</section>' +
      '<section class="ai-card ai-card-wide">' + flagsHtml + '</section>' +
      '<section class="ai-card ai-card-wide"><div class="ai-card-head"><div class="ai-title"><span class="section-icon">' + K.icon('scan') + '</span><div><h3>Extracted text</h3><p>' + K.esc(d.ocr_engine === 'none' ? 'No OCR engine available' : 'Engine: ' + d.ocr_engine) + ' · ' + words + ' words · status: ' + K.esc(d.ocr_status) + '</p></div></div></div>' +
        (d.ocr_text ? '<pre class="extracted-text" tabindex="0">' + K.esc(d.ocr_text) + '</pre>' : '<div class="inline-empty">' + K.icon('scan') + '<p>No text has been extracted for this version. Text-based PDFs, DOCX, TXT, and CSV files work out of the box. For scanned images and PDFs, install <strong>Tesseract</strong> (and <strong>pdftotext</strong> for PDFs), then upload a new version.</p></div>') +
      '</section>' +
    '</div>';
  };

  Docs.versionsHtml = function (state) {
    const data = state.data, d = data.document, p = data.permissions;
    const versions = data.versions || [];
    if (!versions.length) return '<div class="inline-empty">' + K.icon('history') + '<p>No versions recorded.</p></div>';
    if (!versions.some((v) => v.id === state.compareFrom)) state.compareFrom = (versions[1] || versions[0]).id;
    if (!versions.some((v) => v.id === state.compareTo)) state.compareTo = versions[0].id;
    const options = (selected) => versions.map((v) => '<option value="' + K.esc(v.id) + '"' + (v.id === selected ? ' selected' : '') + '>v' + v.version_no + ' · ' + K.esc(K.fmtDate(v.created_at, 'short')) + ' · ' + K.esc(v.original_name) + '</option>').join('');
    let compareHtml = '';
    if (state.compare) {
      const c = state.compare;
      if (!c.text_available) compareHtml = '<div class="alert alert-info">' + K.icon('info') + '<div>' + K.esc(c.message || 'No extracted text is available for these versions.') + '</div></div>';
      else compareHtml = '<div class="compare-result"><div class="compare-summary"><strong>v' + c.from.version_no + ' → v' + c.to.version_no + '</strong><span class="diff-count add">+' + c.added + ' added</span><span class="diff-count del">−' + c.removed + ' removed</span></div><div class="diff-view" tabindex="0" aria-label="Text difference">' + c.diff.map((line) => '<div class="diff-line diff-' + line.type + '"><span class="diff-sign">' + (line.type === 'add' ? '+' : line.type === 'del' ? '−' : ' ') + '</span><span>' + (K.esc(line.text) || '&nbsp;') + '</span></div>').join('') + '</div></div>';
    }
    const rows = versions.map((v) => {
      const current = v.version_no === d.current_version;
      return '<div class="version-item' + (current ? ' current' : '') + '">' +
        '<div class="version-badge">v' + v.version_no + '</div>' +
        '<div class="version-main"><div class="version-title-row"><strong>' + K.esc(v.original_name) + '</strong>' + (current ? '<span class="pill pill-approved pill-xs">Current</span>' : '') + '</div>' +
          '<p>' + K.esc(v.note || '') + '</p><div class="version-meta"><span>' + K.fmtBytes(v.size) + '</span><span>' + K.esc(K.fmtDate(v.created_at, 'datetime')) + '</span><span>' + K.esc(v.uploaded_by_name) + '</span><span>OCR: ' + K.esc(v.ocr_status) + '</span></div></div>' +
        '<div class="version-actions"><button type="button" class="icon-btn" data-action="preview-version" data-vid="' + K.esc(v.id) + '" title="Preview version ' + v.version_no + '" aria-label="Preview version ' + v.version_no + '">' + K.icon('eye') + '</button>' +
          '<button type="button" class="icon-btn" data-action="download-version" data-vid="' + K.esc(v.id) + '" title="Download version ' + v.version_no + '" aria-label="Download version ' + v.version_no + '">' + K.icon('download') + '</button>' +
          (p.can_edit && !current ? '<button type="button" class="btn btn-secondary btn-sm" data-action="restore-version" data-vid="' + K.esc(v.id) + '">' + K.icon('restore') + 'Roll back</button>' : '') + '</div>' +
      '</div>';
    }).join('');
    return '<div class="versions-layout">' +
      '<section class="version-compare"><div class="ai-card-head"><div class="ai-title"><span class="section-icon">' + K.icon('chart') + '</span><div><h3>Compare versions</h3><p>See what changed in the extracted text between two versions.</p></div></div></div>' +
        '<div class="compare-controls"><div class="field"><label for="compare-from">Older version</label><select id="compare-from" data-compare-from>' + options(state.compareFrom) + '</select></div><span class="compare-arrow">' + K.icon('arrowRight') + '</span><div class="field"><label for="compare-to">Newer version</label><select id="compare-to" data-compare-to>' + options(state.compareTo) + '</select></div><button type="button" class="btn btn-primary" data-action="compare">' + K.icon('chart') + 'Compare</button></div>' + compareHtml + '</section>' +
      '<section class="version-history"><div class="ai-card-head"><div class="ai-title"><span class="section-icon">' + K.icon('history') + '</span><div><h3>Version history</h3><p>' + versions.length + ' stored version' + (versions.length === 1 ? '' : 's') + '. Every version keeps its own encrypted file.</p></div></div></div><div class="version-list">' + rows + '</div>' +
        '<p class="preview-help">' + K.icon('info') + ' Rolling back creates a new version from the old file, so nothing is lost. Approved or published documents return to review when their file changes.</p></section>' +
    '</div>';
  };

  Docs.commentsHtml = function (state) {
    const data = state.data, d = data.document, p = data.permissions;
    const comments = data.comments || [];
    const list = comments.length ? '<div class="comment-list">' + comments.map((c) => (
      '<article class="comment-item"><div class="comment-head">' + K.avatar(c.author_name, '#6366f1', 'sm') + '<div class="comment-by"><strong>' + K.esc(c.author_name) + '</strong><span>' + K.esc(K.fmtDate(c.created_at, 'datetime')) + '</span></div>' + (c.can_delete ? '<button type="button" class="icon-btn icon-btn-sm icon-btn-danger" data-action="delete-comment" data-cid="' + K.esc(c.id) + '" title="Delete comment" aria-label="Delete comment">' + K.icon('trash') + '</button>' : '') + '</div>' +
        ((c.page || c.anchor_text) ? '<div class="annotation-box"><span class="annotation-tag">' + K.icon('bookmark') + 'Annotation' + (c.page ? ' · page ' + c.page : '') + '</span>' + (c.anchor_text ? '<blockquote>' + K.esc(c.anchor_text) + '</blockquote>' : '') + '</div>' : '') +
        '<p class="comment-body">' + K.esc(c.body).replace(/\n/g, '<br>') + '</p></article>'
    )).join('') + '</div>' : '<div class="inline-empty">' + K.icon('message') + '<p>No comments yet. Start the conversation or add an annotation with a page number and quoted text.</p></div>';
    const form = p.can_comment ? '<form class="comment-form" data-dform="comment"><div class="field"><label for="comment-body">Add a comment</label><textarea id="comment-body" name="body" rows="3" maxlength="2000" required placeholder="Share feedback, ask a question, or note a change..."></textarea></div>' +
      '<div class="comment-annotation-row"><div class="field"><label for="comment-page">Page <span class="label-optional">optional</span></label><input id="comment-page" name="page" type="number" min="1" max="10000" placeholder="e.g. 4"></div><div class="field"><label for="comment-anchor">Quote to annotate <span class="label-optional">optional</span></label><input id="comment-anchor" name="anchor_text" type="text" maxlength="300" placeholder="Paste the text you are commenting on"></div></div>' +
      '<div class="form-error-box" hidden></div><div class="form-actions"><button type="submit" class="btn btn-primary">' + K.icon('send') + 'Post comment</button></div></form>' : '<p class="preview-help">' + K.icon('lock') + ' Comments are read-only for you on this document.</p>';
    return '<div class="comments-layout">' + list + form + '</div>';
  };

  Docs.activityHtml = function (state) {
    const items = state.data.activity || [];
    if (!items.length) return '<div class="inline-empty">' + K.icon('activity') + '<p>No activity has been recorded for this document yet.</p></div>';
    return '<div class="activity-card"><div class="activity-list">' + items.map((log) => Docs.auditLine(log)).join('') + '</div><p class="preview-help">' + K.icon('shield') + ' Activity entries are stored in the tamper-evident audit chain. Each entry includes a SHA-256 hash of the previous one.</p></div>';
  };

  Docs.sideHtml = function (state) {
    const data = state.data, d = data.document, p = data.permissions;
    let html = '';
    if (d.deleted_at) {
      html += '<div class="side-card trash-side"><h3>' + K.icon('trash') + 'In trash</h3><p>Deleted ' + K.esc(K.timeAgo(d.deleted_at)) + (d.deleted_by_name ? ' by ' + K.esc(d.deleted_by_name) : '') + '. ' + (d.legal_hold ? 'A legal hold is active.' : 'Restore it to make it active again.') + '</p><div class="side-actions">' +
        (p.can_restore ? '<button type="button" class="btn btn-primary btn-sm" data-action="restore">' + K.icon('restore') + 'Restore document</button>' : '') +
        (p.can_force_delete ? '<button type="button" class="btn btn-danger-ghost btn-sm" data-action="force-delete">' + K.icon('trash') + 'Delete forever</button>' : '') + '</div></div>';
    }
    html += '<div class="side-card"><h3>Actions</h3><div class="side-actions">' +
      '<button type="button" class="btn btn-primary btn-sm btn-block" data-action="download">' + K.icon('download') + 'Download' + (d.current_version > 1 ? ' current version' : '') + '</button>' +
      (p.can_edit_raw ? '<button type="button" class="btn btn-secondary btn-sm btn-block" data-action="edit">' + K.icon('edit') + 'Edit details</button>' : '') +
      (p.can_edit_raw ? '<button type="button" class="btn btn-secondary btn-sm btn-block" data-action="replace-file"' + (p.locked_by_other ? ' disabled' : '') + '>' + K.icon('upload') + 'Replace file (new version)</button>' : '') +
      (p.locked_by_other ? '<div class="side-note lock-note">' + K.icon('lock') + '<span>Checked out by <strong>' + K.esc(d.checked_out_by_name || 'another user') + '</strong>. Editing and file changes are locked until it is checked in.</span></div>' : '') +
      (p.can_delete ? '<button type="button" class="btn btn-danger-ghost btn-sm btn-block" data-action="delete">' + K.icon('trash') + 'Move to trash</button>' : '') +
    '</div></div>';

    // Workflow
    const steps = [['draft', 'Draft'], ['review', 'Review'], ['approved', 'Approved'], ['published', 'Published']];
    const currentIdx = d.status === 'rejected' ? 1 : Math.max(0, steps.findIndex((s) => s[0] === d.status));
    let workflow = '<div class="side-card"><h3>' + K.icon('scale') + 'Approval workflow</h3><ol class="stepper" aria-label="Workflow progress">' + steps.map(([key, label], idx) => {
      let cls = idx < currentIdx ? 'done' : idx === currentIdx ? 'current' : '';
      if (d.status === 'rejected' && idx === 1) cls = 'current rejected';
      if (d.status === 'published') cls = 'done';
      return '<li class="step ' + cls + '"><span class="step-dot">' + (cls.includes('done') ? K.icon('check') : idx + 1) + '</span><span>' + label + '</span></li>';
    }).join('') + '</ol>';
    if (d.status === 'rejected') workflow += '<div class="workflow-note rejected">' + K.icon('alert') + '<div><strong>Rejected' + (d.approved_by_name ? ' by ' + K.esc(d.approved_by_name) : '') + '</strong><p>' + K.esc(d.approval_note || 'Changes were requested.') + '</p></div></div>';
    else if (d.approval_note && ['approved', 'published'].includes(d.status)) workflow += '<div class="workflow-note approved">' + K.icon('check') + '<div><strong>Approved' + (d.approved_by_name ? ' by ' + K.esc(d.approved_by_name) : '') + '</strong>' + (d.approval_note ? '<p>' + K.esc(d.approval_note) + '</p>' : '') + '</div></div>';
    workflow += '<div class="side-actions">';
    if (!d.deleted_at) {
      if (['draft', 'rejected'].includes(d.status) && p.can_edit_raw) workflow += '<button type="button" class="btn btn-primary btn-sm btn-block" data-action="submit-workflow"' + (p.locked_by_other ? ' disabled' : '') + '>' + K.icon('send') + (d.status === 'rejected' ? 'Resubmit for review' : 'Submit for review') + '</button>';
      if (d.status === 'review' && p.can_approve) workflow += '<div class="split-actions"><button type="button" class="btn btn-primary btn-sm" data-action="approve">' + K.icon('check') + 'Approve</button><button type="button" class="btn btn-danger-ghost btn-sm" data-action="reject">' + K.icon('x') + 'Reject</button></div>';
      if (d.status === 'approved' && p.can_publish) workflow += '<button type="button" class="btn btn-primary btn-sm btn-block" data-action="publish">' + K.icon('globe') + 'Publish document</button>';
    }
    workflow += '</div>';
    if (!d.deleted_at && d.status === 'draft') workflow += '<p class="side-hint">Submit when the draft is ready. Staff and admins get a notification to review it.</p>';
    if (!d.deleted_at && d.status === 'review' && !p.can_approve) workflow += '<p class="side-hint">Waiting for a staff member or admin to approve or reject this document.</p>';
    if (!d.deleted_at && d.status === 'approved' && !p.can_publish) workflow += '<p class="side-hint">An approved document can be published by the owner, staff, or an admin.</p>';
    workflow += '</div>';
    html += workflow;

    // Check-out / lock
    if (p.can_edit_raw || d.checked_out_by) {
      html += '<div class="side-card"><h3>' + K.icon(d.checked_out_by ? 'lock' : 'unlock') + 'Check-in / check-out</h3>';
      if (d.checked_out_by) {
        html += '<div class="lock-banner' + (p.checked_out_by_me ? ' mine' : '') + '">' + K.icon('lock') + '<div><strong>' + (p.checked_out_by_me ? 'Checked out by you' : 'Checked out by ' + K.esc(d.checked_out_by_name || 'another user')) + '</strong><span>' + K.esc(K.fmtDate(d.checked_out_at, 'datetime')) + '</span></div></div><div class="side-actions">' +
          ((p.checked_out_by_me || p.is_admin) ? '<button type="button" class="btn btn-secondary btn-sm btn-block" data-action="checkin">' + K.icon('unlock') + (p.checked_out_by_me ? 'Check in' : 'Release lock (admin)') + '</button>' : '') + '</div>' +
          (p.locked_by_other && !p.is_admin ? '<p class="side-hint">You can still view, comment, and download. Editing unlocks when the document is checked in.</p>' : '');
      } else if (p.can_edit) {
        html += '<p class="side-hint">Check out the document to lock it while you edit. Other editors see it as read-only until you check it back in.</p><div class="side-actions"><button type="button" class="btn btn-secondary btn-sm btn-block" data-action="checkout">' + K.icon('lock') + 'Check out</button></div>';
      } else {
        html += '<p class="side-hint">The document is in trash, so check-out is unavailable.</p>';
      }
      html += '</div>';
    }

    // Sharing
    if (p.can_share || data.shares.length) {
      html += '<div class="side-card"><h3>' + K.icon('share') + 'People with access</h3>';
      if (data.shares.length) {
        html += '<div class="share-list">' + data.shares.map((s) => '<div class="share-row">' + K.avatar(s.name, s.avatar_color, 'sm') + '<div class="share-who"><strong>' + K.esc(s.name) + '</strong><span>' + K.esc(s.email) + '</span></div><span class="perm-chip perm-' + s.permission + '">' + (s.permission === 'edit' ? 'Can edit' : 'Can view') + '</span>' + (p.can_share ? '<button type="button" class="icon-btn icon-btn-sm icon-btn-danger" data-action="remove-share" data-sid="' + K.esc(s.id) + '" title="Remove access" aria-label="Remove access for ' + K.esc(s.name) + '">' + K.icon('x') + '</button>' : '') + '</div>').join('') + '</div>';
      } else {
        html += '<p class="side-hint">Only you' + (p.is_admin ? ' and admins' : '') + ' can open this document right now.</p>';
      }
      if (p.can_share && !d.deleted_at) {
        const people = ((App.metaCache && App.metaCache.people) || []).filter((person) => person.id !== d.owner_id && !data.shares.some((s) => s.user_id === person.id));
        if (people.length) {
          html += '<form class="share-form" data-dform="share"><div class="field"><label for="share-email">Share with</label><select id="share-email" name="email" required><option value="">Choose a person...</option>' + people.map((person) => '<option value="' + K.esc(person.email) + '">' + K.esc(person.name) + ' · ' + K.esc(person.email) + '</option>').join('') + '</select></div>' +
            '<div class="field"><label for="share-perm">Permission</label><select id="share-perm" name="permission"><option value="view">Can view - preview, download, comment</option><option value="edit">Can edit - also edit details and upload versions</option></select></div><button type="submit" class="btn btn-secondary btn-sm btn-block">' + K.icon('share') + 'Share document</button></form>';
        } else {
          html += '<p class="side-hint">Everyone in the workspace already has access. Invite more people from Admin → Users.</p>';
        }
      }
      html += '</div>';
    }

    // E-signature
    html += '<div class="side-card"><h3>' + K.icon('edit') + 'Electronic signature</h3>';
    if (d.esign) {
      html += '<div class="signature-box"><div class="signature-script">' + K.esc(d.esign.signer_name) + '</div><div class="signature-meta"><strong>Signed electronically</strong><span>' + K.esc(d.esign.signer_email || '') + '</span><span>' + K.esc(K.fmtDate(d.esign.signed_at, 'datetime')) + ' · version ' + (d.esign.version_no || '-') + '</span></div>' +
        '<button type="button" class="hash-copy" data-action="copy-sig" title="Copy signature hash">' + K.icon('copy') + '<span>' + K.esc(String(d.esign.signature_hash || '').slice(0, 20)) + '...</span></button></div><p class="side-hint">The signature binds your name, account, time, and the file SHA-256 of version ' + (d.esign.version_no || '-') + '. It is a simple electronic signature; it is not a qualified eIDAS certificate.</p>';
    } else if (p.can_sign) {
      if (['approved', 'published'].includes(d.status)) html += '<p class="side-hint">Sign this version electronically. Your name, account, time, and the file hash are recorded in the audit trail.</p><div class="side-actions"><button type="button" class="btn btn-secondary btn-sm btn-block" data-action="sign">' + K.icon('edit') + 'Sign this document</button></div>';
      else html += '<p class="side-hint">Signing becomes available after the document is approved or published.</p>';
    } else {
      html += '<p class="side-hint">This version is not signed. The owner or an editor can sign it once it is approved.</p>';
    }
    html += '</div>';

    // Compliance card
    html += '<div class="side-card"><h3>' + K.icon('shield') + 'Compliance &amp; file facts</h3><dl class="fact-list">' +
      '<div><dt>Expiry date</dt><dd>' + (d.expiry_date ? K.esc(K.fmtDate(d.expiry_date + 'T12:00:00Z', 'date')) : '-') + '</dd></div>' +
      '<div><dt>Retention until</dt><dd>' + (d.retention_until ? K.esc(K.fmtDate(d.retention_until, 'date')) : 'Not scheduled') + '</dd></div>' +
      '<div><dt>Malware scan</dt><dd><span class="mini-badge ' + (d.scan_status === 'clean' ? 'signed' : '') + '">' + K.esc(d.scan_status === 'clean' ? 'ClamAV clean' : d.scan_status === 'basic_clean' ? 'Basic scan' : d.scan_status) + '</span></dd></div>' +
      '<div><dt>OCR / text</dt><dd>' + K.esc(d.ocr_status) + (d.ocr_engine && d.ocr_engine !== 'none' ? ' · ' + K.esc(d.ocr_engine) : '') + '</dd></div>' +
      '<div><dt>Versions</dt><dd>' + d.version_count + ' · ' + K.fmtBytes(d.total_size) + ' stored</dd></div>' +
      '<div><dt>SHA-256</dt><dd><button type="button" class="hash-copy" data-action="copy-sha" title="Copy full SHA-256"><span>' + K.esc(String(d.sha256 || '').slice(0, 16)) + '...</span>' + K.icon('copy') + '</button></dd></div>' +
      '</dl>' +
      (d.legal_hold ? '<div class="hold-box">' + K.icon('lock') + '<div><strong>Legal hold active</strong><span>' + K.esc(d.legal_hold_reason || '') + (d.legal_hold_by ? ' · ' + K.esc(d.legal_hold_by) : '') + '</span></div></div>' : '') +
      (p.can_manage_hold ? '<div class="side-actions"><button type="button" class="btn ' + (d.legal_hold ? 'btn-secondary' : 'btn-danger-ghost') + ' btn-sm btn-block" data-action="hold">' + K.icon(d.legal_hold ? 'unlock' : 'lock') + (d.legal_hold ? 'Release legal hold' : 'Apply legal hold') + '</button></div>' : '') +
      '</div>';
    html += '<input type="file" id="replace-file-input" class="sr-only" tabindex="-1" aria-hidden="true" accept="' + K.esc(((App.metaCache && App.metaCache.allowed_extensions) || ['pdf', 'docx', 'png', 'jpg', 'jpeg', 'webp']).map((e) => '.' + e).join(',')) + '">';
    return html;
  };

  Docs.refreshDetail = function (modal, state, message) {
    if (!modal._open) return;
    if (message) K.toast(message);
    Docs.renderDetail(modal, state);
    App.softRefresh();
  };

  Docs.handleAction = async function (modal, state, action, el) {
    const data = state.data, d = data.document, p = data.permissions;
    const busy = (on) => { if (!el) return; el.disabled = on; el.classList.toggle('is-busy', on); };
    const simple = async (fn) => {
      busy(true);
      try { await fn(); } catch (err) { K.toast(err.message, 'error'); } finally { busy(false); }
    };
    try {
      if (action === 'preview-version') { state.versionId = el.dataset.vid; state.tab = 'preview'; Docs.renderDetail(modal, state); return; }
      if (action === 'preview-current') { state.versionId = null; state.tab = 'preview'; Docs.renderDetail(modal, state); return; }
      if (action === 'download') { K.download('/documents/' + d.id + '/download'); return; }
      if (action === 'download-version') { K.download('/documents/' + d.id + '/versions/' + el.dataset.vid + '/download'); return; }
      if (action === 'replace-file') { const input = modal.body.querySelector('#replace-file-input'); if (input) input.click(); return; }
      if (action === 'edit') { Docs.openEdit(modal, state); return; }
      if (action === 'delete') {
        if (!(await K.confirm({ title: 'Move to trash?', message: '"' + d.title + '" will move to trash. You can restore it later if it is not under legal hold.', confirmLabel: 'Move to trash', danger: true }))) return;
        await simple(async () => {
          const res = await K.api('/documents/' + d.id, { method: 'DELETE', body: { reason: 'Moved to trash from document view' } });
          state.data = res.data; state.versionId = null; state.compare = null; state.compareFrom = null; state.compareTo = null;
          K.toast('Moved to trash.'); await App.refreshMeta(true); Docs.renderDetail(modal, state); App.softRefresh();
        }); return;
      }
      if (action === 'restore') {
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/restore', { method: 'POST' });
          state.data = res.data; K.toast('Document restored.'); await App.refreshMeta(true); Docs.renderDetail(modal, state); App.softRefresh();
        }); return;
      }
      if (action === 'force-delete') {
        if (!(await K.confirm({ title: 'Delete forever?', message: '"' + d.title + '" and all its encrypted versions, comments, and shares will be permanently removed. This cannot be undone.', confirmLabel: 'Delete forever', danger: true }))) return;
        await simple(async () => {
          await K.api('/documents/' + d.id + '/force', { method: 'DELETE' });
          modal.close(); K.toast('Document permanently deleted.'); await App.refreshMeta(true); App.softRefresh();
        }); return;
      }
      if (action === 'submit-workflow' || action === 'approve' || action === 'publish') {
        const map = { 'submit-workflow': 'submit', approve: 'approve', publish: 'publish' };
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/workflow', { method: 'POST', body: { action: map[action] } });
          state.data = res.data; K.toast(res.message || 'Workflow updated.'); await App.refreshMeta(true); Docs.renderDetail(modal, state); App.softRefresh();
        }); return;
      }
      if (action === 'reject') { Docs.openReject(modal, state); return; }
      if (action === 'checkout') {
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/checkout', { method: 'POST' });
          state.data = res.data; K.toast('Checked out. You can edit this document now.'); Docs.renderDetail(modal, state); App.softRefresh();
        }); return;
      }
      if (action === 'checkin') {
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/checkin', { method: 'POST' });
          state.data = res.data; K.toast('Checked in.'); Docs.renderDetail(modal, state); App.softRefresh();
        }); return;
      }
      if (action === 'remove-share') {
        if (!(await K.confirm({ title: 'Remove access?', message: 'This person will no longer be able to open or download the document. They get a notification.', confirmLabel: 'Remove access', danger: true }))) return;
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/share/' + el.dataset.sid, { method: 'DELETE' });
          state.data = res.data; K.toast('Access removed.'); Docs.renderDetail(modal, state); App.softRefresh();
        }); return;
      }
      if (action === 'delete-comment') {
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/comments/' + el.dataset.cid, { method: 'DELETE' });
          state.data = res.data; K.toast('Comment deleted.'); Docs.renderDetail(modal, state);
        }); return;
      }
      if (action === 'restore-version') {
        const v = data.versions.find((x) => x.id === el.dataset.vid);
        if (!(await K.confirm({ title: 'Roll back to version ' + (v ? v.version_no : '') + '?', message: 'Kaghaz creates a new version from the old file, so nothing is lost. If this document is approved or published, it returns to review.', confirmLabel: 'Roll back', danger: false }))) return;
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/versions/' + el.dataset.vid + '/restore', { method: 'POST' });
          state.data = res.data; state.tab = 'versions'; state.versionId = null; state.compare = null; state.compareFrom = null; state.compareTo = null; state.summary = null; state.ask = null;
          K.toast(res.message || 'Rolled back.'); await App.refreshMeta(true); Docs.renderDetail(modal, state); App.softRefresh();
        }); return;
      }
      if (action === 'compare') {
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/versions/compare?' + K.query({ from: state.compareFrom, to: state.compareTo }));
          state.compare = res.data; Docs.renderDetail(modal, state);
        }); return;
      }
      if (action === 'summary') {
        await simple(async () => {
          const res = await K.api('/documents/' + d.id + '/summary');
          state.summary = res.data; state.tab = 'text'; Docs.renderDetail(modal, state);
        }); return;
      }
      if (action === 'sign') { Docs.openSign(modal, state); return; }
      if (action === 'hold') { Docs.openHold(modal, state); return; }
      if (action === 'copy-sha' || action === 'copy-sig') {
        const value = action === 'copy-sha' ? d.sha256 : (d.esign && d.esign.signature_hash) || '';
        try { await navigator.clipboard.writeText(value); K.toast('Copied to clipboard.'); } catch (e) { K.toast('Copy failed. Select the text manually.', 'error'); }
        return;
      }
    } catch (err) {
      K.toast(err.message, 'error');
      busy(false);
    }
  };

  Docs.handleForm = async function (modal, state, form) {
    const data = state.data, d = data.document;
    const kind = form.dataset.dform;
    const errBox = form.querySelector('.form-error-box');
    const showErr = (message) => { if (errBox) { errBox.hidden = false; errBox.innerHTML = K.formError(message); } else K.toast(message, 'error'); };
    if (errBox) errBox.hidden = true;
    const btn = form.querySelector('button[type="submit"]');
    try {
      if (kind === 'comment') {
        const body = String(form.elements.body.value || '').trim();
        if (!body) { showErr('Write a comment first.'); return; }
        if (btn) { btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Posting...'; }
        const payload = { body, page: form.elements.page.value ? Number(form.elements.page.value) : null, anchor_text: String(form.elements.anchor_text.value || '').trim() };
        const res = await K.api('/documents/' + d.id + '/comments', { method: 'POST', body: payload });
        state.data = res.data; K.toast('Comment added.'); Docs.renderDetail(modal, state); App.softRefresh();
      } else if (kind === 'share') {
        const email = form.elements.email.value;
        const permission = form.elements.permission.value;
        if (!email) { showErr('Choose a person to share with.'); return; }
        if (btn) { btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Sharing...'; }
        const res = await K.api('/documents/' + d.id + '/share', { method: 'POST', body: { email, permission } });
        state.data = res.data; K.toast('Sharing updated.'); Docs.renderDetail(modal, state); App.softRefresh();
      } else if (kind === 'ask') {
        const question = String(form.elements.question.value || '').trim();
        if (question.length < 2) { showErr('Type a question about the document.'); return; }
        if (btn) { btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Searching...'; }
        const res = await K.api('/documents/' + d.id + '/ask', { method: 'POST', body: { question } });
        state.ask = res.data; state.tab = 'text'; Docs.renderDetail(modal, state);
      }
    } catch (err) {
      if (btn) { btn.disabled = false; btn.innerHTML = kind === 'comment' ? K.icon('send') + 'Post comment' : kind === 'share' ? K.icon('share') + 'Share document' : K.icon('sparkles') + 'Ask'; }
      showErr(err.message);
    }
  };

  Docs.openEdit = async function (detailModal, state) {
    let meta;
    try { meta = await App.refreshMeta(true); } catch (err) { K.toast(err.message, 'error'); return; }
    const d = state.data.document;
    const body =
      '<form id="edit-doc-form" class="form-grid" novalidate>' +
        '<div class="field"><label for="edit-title">Title</label><input id="edit-title" name="title" type="text" maxlength="180" required autofocus value="' + K.esc(d.title) + '"></div>' +
        '<div class="form-grid two"><div class="field"><label for="edit-category">Category</label><select id="edit-category" name="category_id"><option value="">Uncategorized</option>' + (meta.categories || []).map((c) => '<option value="' + K.esc(c.id) + '"' + (c.id === d.category_id ? ' selected' : '') + '>' + K.esc(c.name) + '</option>').join('') + '</select></div>' +
        '<div class="field"><label for="edit-folder">Folder</label><select id="edit-folder" name="folder_id"><option value="">No folder</option>' + (meta.folders || []).map((f) => '<option value="' + K.esc(f.id) + '"' + (f.id === d.folder_id ? ' selected' : '') + '>' + K.esc(f.name) + (f.scope === 'global' ? ' · Shared' : '') + '</option>').join('') + '</select></div></div>' +
        '<div class="form-grid two"><div class="field"><label for="edit-tags">Tags</label><input id="edit-tags" name="tags" type="text" value="' + K.esc((d.tags || []).join(', ')) + '" placeholder="contract, hr, signed"><span class="field-hint">Separate tags with commas.</span></div>' +
        '<div class="field"><label for="edit-expiry">Expiry date <span class="label-optional">optional</span></label><input id="edit-expiry" name="expiry_date" type="date" value="' + K.esc(d.expiry_date || '') + '"></div></div>' +
        '<div class="field"><label for="edit-description">Description</label><textarea id="edit-description" name="description" rows="3" maxlength="2000">' + K.esc(d.description || '') + '</textarea></div>' +
        '<div class="form-error-box" hidden></div>' +
        '<div class="modal-actions"><button type="button" class="btn btn-secondary" data-edit-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-primary">' + K.icon('check') + 'Save changes</button></div>' +
      '</form>';
    const editModal = K.modal({ title: 'Edit document details', subtitle: 'Changes are recorded in the audit trail.', size: 'lg', body });
    const form = editModal.body.querySelector('#edit-doc-form');
    editModal.body.querySelector('[data-edit-cancel]').addEventListener('click', editModal.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const payload = { title: form.elements.title.value.trim(), category_id: form.elements.category_id.value, folder_id: form.elements.folder_id.value, tags: form.elements.tags.value, expiry_date: form.elements.expiry_date.value, description: form.elements.description.value };
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Saving...';
        const res = await K.api('/documents/' + d.id, { method: 'PUT', body: payload });
        editModal.close(); state.data = res.data; K.toast('Document details saved.'); await App.refreshMeta(true); Docs.renderDetail(detailModal, state); App.softRefresh();
      } catch (err) {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; btn.innerHTML = K.icon('check') + 'Save changes';
        errBox.hidden = false; errBox.innerHTML = K.formError(err.message);
      }
    });
  };

  Docs.openReplace = function (detailModal, state, file) {
    const d = state.data.document;
    const body =
      '<form id="replace-form" class="form-grid" novalidate>' +
        '<div class="selected-file">' + K.icon('file') + '<div><strong>' + K.esc(file.name) + '</strong><span>' + K.fmtBytes(file.size) + ' · uploads as version ' + (d.version_count + 1) + '</span></div></div>' +
        '<div class="alert alert-info">' + K.icon('info') + '<div>The new file is validated, scanned, OCR-processed, and encrypted. The current version stays in history. ' + (['approved', 'published'].includes(d.status) ? 'Because this document is ' + (d.status === 'published' ? 'published' : 'approved') + ', it returns to review.' : '') + '</div></div>' +
        '<div class="field"><label for="replace-note">Version note <span class="label-optional">optional</span></label><input id="replace-note" name="note" type="text" maxlength="240" placeholder="What changed in this version?"></div>' +
        '<div class="form-error-box" hidden></div>' +
        '<div class="modal-actions"><button type="button" class="btn btn-secondary" data-replace-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-primary">' + K.icon('upload') + 'Upload new version</button></div>' +
      '</form>';
    const replaceModal = K.modal({ title: 'Replace file with a new version', subtitle: 'A new version is added; the old one stays in history.', size: 'md', body });
    const form = replaceModal.body.querySelector('#replace-form');
    replaceModal.body.querySelector('[data-replace-cancel]').addEventListener('click', replaceModal.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const fd = new FormData();
      fd.append('file', file, file.name);
      fd.append('note', form.elements.note.value.trim());
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true; btn.innerHTML = K.spinnerHtml + ' Encrypting new version...';
        const res = await K.api('/documents/' + d.id + '/versions', { method: 'POST', formData: fd });
        replaceModal.close(); state.data = res.data; state.versionId = null; state.tab = 'preview'; state.summary = null; state.ask = null; state.compare = null; state.compareFrom = null; state.compareTo = null;
        K.toast(res.message || 'New version uploaded.'); await App.refreshMeta(true); Docs.renderDetail(detailModal, state); App.softRefresh();
      } catch (err) {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; btn.innerHTML = K.icon('upload') + 'Upload new version';
        errBox.hidden = false; errBox.innerHTML = K.formError(err.message);
      }
    });
  };

  Docs.openReject = function (detailModal, state) {
    const d = state.data.document;
    const body =
      '<form id="reject-form" class="form-grid" novalidate><div class="alert alert-warning">' + K.icon('alert') + '<div>The owner and everyone with access get a notification with your note. They can fix the issue and resubmit.</div></div>' +
        '<div class="field"><label for="reject-note">Reason for rejection</label><textarea id="reject-note" name="note" rows="4" maxlength="500" required autofocus placeholder="Explain what must change before this document can be approved."></textarea></div>' +
        '<div class="form-error-box" hidden></div><div class="modal-actions"><button type="button" class="btn btn-secondary" data-reject-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-danger">' + K.icon('x') + 'Reject document</button></div></form>';
    const m = K.modal({ title: 'Reject "' + d.title + '"', subtitle: 'The note is required and shown to the owner.', size: 'md', body });
    const form = m.body.querySelector('#reject-form');
    m.body.querySelector('[data-reject-cancel]').addEventListener('click', m.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const note = form.elements.note.value.trim();
      if (!note) { errBox.hidden = false; errBox.innerHTML = K.formError('Add a reason for rejecting the document.'); return; }
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true;
        const res = await K.api('/documents/' + d.id + '/workflow', { method: 'POST', body: { action: 'reject', note } });
        m.close(); state.data = res.data; K.toast(res.message || 'Document rejected.'); await App.refreshMeta(true); Docs.renderDetail(detailModal, state); App.softRefresh();
      } catch (err) { const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; errBox.hidden = false; errBox.innerHTML = K.formError(err.message); }
    });
  };

  Docs.openSign = function (detailModal, state) {
    const d = state.data.document;
    const body =
      '<form id="sign-form" class="form-grid" novalidate><div class="alert alert-info">' + K.icon('shield') + '<div>You are signing <strong>version ' + d.current_version + '</strong> of "' + K.esc(d.title) + '". Your name, account email, time, IP address, and the file hash are stored with the signature and in the audit trail.</div></div>' +
        '<div class="field"><label for="sign-name">Type your full legal name</label><input id="sign-name" name="name" type="text" maxlength="100" required value="' + K.esc(App.user.name) + '"></div>' +
        '<label class="check-label sign-consent"><input type="checkbox" name="consent" id="sign-consent" required><span>I agree that my electronic signature is legally binding for this document, and I have reviewed the file.</span></label>' +
        '<div class="form-error-box" hidden></div><div class="modal-actions"><button type="button" class="btn btn-secondary" data-sign-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-primary">' + K.icon('edit') + 'Sign document</button></div></form>';
    const m = K.modal({ title: 'Sign this document', subtitle: 'Simple electronic signature recorded on this version.', size: 'md', body });
    const form = m.body.querySelector('#sign-form');
    m.body.querySelector('[data-sign-cancel]').addEventListener('click', m.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const name = form.elements.name.value.trim();
      const consent = form.elements.consent.checked;
      if (name.length < 2) { errBox.hidden = false; errBox.innerHTML = K.formError('Type your full name to sign.'); return; }
      if (!consent) { errBox.hidden = false; errBox.innerHTML = K.formError('Confirm that you agree to sign electronically.'); return; }
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true;
        const res = await K.api('/documents/' + d.id + '/esign', { method: 'POST', body: { name, consent } });
        m.close(); state.data = res.data; K.toast('Document signed electronically.'); Docs.renderDetail(detailModal, state); App.softRefresh();
      } catch (err) { const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; errBox.hidden = false; errBox.innerHTML = K.formError(err.message); }
    });
  };

  Docs.openHold = async function (detailModal, state) {
    const d = state.data.document;
    if (d.legal_hold) {
      if (!(await K.confirm({ title: 'Release legal hold?', message: 'The document can be deleted, purged by retention, or removed with its owner again. The release is recorded in the audit trail.', confirmLabel: 'Release hold' }))) return;
      try {
        const res = await K.api('/documents/' + d.id + '/legal-hold', { method: 'POST', body: { hold: false, reason: 'Released by admin' } });
        state.data = res.data; K.toast('Legal hold released.'); Docs.renderDetail(detailModal, state); App.softRefresh();
      } catch (err) { K.toast(err.message, 'error'); }
      return;
    }
    const body =
      '<form id="hold-form" class="form-grid" novalidate><div class="alert alert-warning">' + K.icon('lock') + '<div>While a legal hold is active, nobody can delete this document, move it to trash, purge it by retention, or delete the account that owns it. The hold survives until an admin releases it.</div></div>' +
        '<div class="field"><label for="hold-reason">Reason or case reference</label><textarea id="hold-reason" name="reason" rows="3" maxlength="400" required autofocus placeholder="e.g. Case 2026-114 - litigation hold requested by counsel"></textarea></div>' +
        '<div class="form-error-box" hidden></div><div class="modal-actions"><button type="button" class="btn btn-secondary" data-hold-cancel>' + K.esc(App.t('common.cancel')) + '</button><button type="submit" class="btn btn-danger">' + K.icon('lock') + 'Apply legal hold</button></div></form>';
    const m = K.modal({ title: 'Apply legal hold', subtitle: 'Freeze deletion and retention actions for this document.', size: 'md', body });
    const form = m.body.querySelector('#hold-form');
    m.body.querySelector('[data-hold-cancel]').addEventListener('click', m.close);
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box'); errBox.hidden = true;
      const reason = form.elements.reason.value.trim();
      if (!reason) { errBox.hidden = false; errBox.innerHTML = K.formError('Add a reason or case reference.'); return; }
      try {
        const btn = form.querySelector('button[type="submit"]'); btn.disabled = true;
        const res = await K.api('/documents/' + d.id + '/legal-hold', { method: 'POST', body: { hold: true, reason } });
        m.close(); state.data = res.data; K.toast('Legal hold applied.'); Docs.renderDetail(detailModal, state); App.softRefresh();
      } catch (err) { const btn = form.querySelector('button[type="submit"]'); btn.disabled = false; errBox.hidden = false; errBox.innerHTML = K.formError(err.message); }
    });
  };
})();
