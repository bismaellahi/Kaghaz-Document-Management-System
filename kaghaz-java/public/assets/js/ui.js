/* Kaghaz DMS - shared UI helpers (icons, formatting, modals, API client). */
(function () {
  'use strict';

  const K = {};
  const BASE = (window.__KAGHAZ__ && window.__KAGHAZ__.base) || '';

  K.esc = function (value) {
    return String(value ?? '').replace(/[&<>"']/g, (ch) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch]));
  };

  const ICONS = {
    dashboard: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
    file: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/><path d="M8 13h8M8 17h6"/>',
    files: '<path d="M15 2H9a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2V7z"/><path d="M15 2v5h5M3 7v13a2 2 0 0 0 2 2h9"/>',
    share: '<circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><path d="m8.6 10.5 6.8-4M8.6 13.5l6.8 4"/>',
    folder: '<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    bell: '<path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9"/><path d="M10 21a2 2 0 0 0 4 0"/>',
    user: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>',
    shield: '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/>',
    users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/>',
    settings: '<path d="M4 6h9M18 6h2M4 12h2M11 12h9M4 18h6M15 18h5"/><circle cx="16" cy="6" r="2"/><circle cx="8" cy="12" r="2"/><circle cx="13" cy="18" r="2"/>',
    activity: '<path d="M3 12h4l3-8 4 16 3-8h4"/>',
    archive: '<rect x="3" y="3" width="18" height="5" rx="1"/><path d="M5 8v11a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8M10 12h4"/>',
    database: '<ellipse cx="12" cy="5" rx="8" ry="3"/><path d="M4 5v6c0 1.7 3.6 3 8 3s8-1.3 8-3V5M4 11v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>',
    download: '<path d="M12 3v12M7 10l5 5 5-5M4 21h16"/>',
    upload: '<path d="M12 21V9M7 14l5-5 5 5M4 3h16"/>',
    trash: '<path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14M10 11v5M14 11v5"/>',
    edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L8 18l-4 1 1-4z"/>',
    eye: '<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
    x: '<path d="M6 6l12 12M18 6 6 18"/>',
    check: '<path d="m4 12 5 5L20 6"/>',
    clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    lock: '<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
    unlock: '<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 7.5-2"/>',
    history: '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5M12 7v5l3 2"/>',
    message: '<path d="M21 15a2 2 0 0 1-2 2H8l-5 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/>',
    tag: '<path d="M20.6 13.4 12 22l-9-9V3h10l7.6 7.6a2 2 0 0 1 0 2.8z"/><circle cx="7.5" cy="7.5" r="1.5"/>',
    alert: '<path d="M10.3 3.6 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.6a2 2 0 0 0-3.4 0z"/><path d="M12 9v4M12 17h.01"/>',
    logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"/>',
    globe: '<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3a15 15 0 0 1 0 18M12 3a15 15 0 0 0 0 18"/>',
    chevronDown: '<path d="m6 9 6 6 6-6"/>',
    chevronRight: '<path d="m9 6 6 6-6 6"/>',
    chevronLeft: '<path d="m15 6-6 6 6 6"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    refresh: '<path d="M21 12a9 9 0 0 1-15 6.7L3 16M3 12a9 9 0 0 1 15-6.7L21 8"/><path d="M3 21v-5h5M21 3v5h-5"/>',
    filter: '<path d="M3 5h18l-7 8v6l-4 2v-8z"/>',
    key: '<circle cx="8" cy="15" r="4"/><path d="m11 12 9-9 3 3-3 3 2 2-3 3-2-2-2 2"/>',
    restore: '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/><path d="M12 8v4l3 2"/>',
    menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7h.01"/>',
    send: '<path d="M22 2 11 13M22 2l-7 20-4-9-9-4z"/>',
    copy: '<rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>',
    chart: '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
    harddrive: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M7 15h.01M11 15h.01M3 11h18"/>',
    sparkles: '<path d="m12 3 1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"/><path d="m19 16 .8 2.2L22 19l-2.2.8L19 22l-.8-2.2L16 19l2.2-.8z"/>',
    mail: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="m3 7 9 6 9-6"/>',
    more: '<circle cx="5" cy="12" r="1.5"/><circle cx="12" cy="12" r="1.5"/><circle cx="19" cy="12" r="1.5"/>',
    scale: '<path d="M12 3v18M7 21h10M5 7h14M5 7l-3 7h6zM19 7l-3 7h6z"/>',
    scan: '<path d="M4 7V5a1 1 0 0 1 1-1h2M17 4h2a1 1 0 0 1 1 1v2M20 17v2a1 1 0 0 1-1 1h-2M7 20H5a1 1 0 0 1-1-1v-2M7 12h10"/>',
    external: '<path d="M14 3h7v7M10 14 21 3M21 14v5a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5"/>',
    arrowRight: '<path d="M5 12h14M13 6l6 6-6 6"/>',
    arrowLeft: '<path d="M19 12H5M11 6l-6 6 6 6"/>',
    downloadCloud: '<path d="M12 13v8M8 17l4 4 4-4M20 16.6A5 5 0 0 0 18 7h-1.3A8 8 0 1 0 4 15.3"/>',
    briefcase: '<rect x="3" y="7" width="18" height="13" rx="2"/><path d="M8 7V5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2M3 13h18"/>',
    bookmark: '<path d="M6 3h12a1 1 0 0 1 1 1v17l-7-4-7 4V4a1 1 0 0 1 1-1z"/>'
  };

  K.icon = function (name, cls) {
    const inner = ICONS[name] || ICONS.file;
    return '<svg class="icon ' + K.esc(cls || '') + '" viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">' + inner + '</svg>';
  };

  K.fmtBytes = function (bytes) {
    const n = Number(bytes) || 0;
    if (n < 1024) return n + ' B';
    const units = ['KB', 'MB', 'GB', 'TB'];
    let value = n / 1024;
    let i = 0;
    while (value >= 1024 && i < units.length - 1) { value /= 1024; i++; }
    return (value >= 100 ? value.toFixed(0) : value.toFixed(1).replace(/\.0$/, '')) + ' ' + units[i];
  };

  K.locale = function () {
    const lang = (window.App && App.lang) || document.documentElement.lang || 'en';
    return ({ en: 'en-GB', ur: 'ur-PK', ar: 'ar', zh: 'zh-CN' })[lang] || 'en-GB';
  };

  K.fmtDate = function (iso, style) {
    if (!iso) return '-';
    const date = new Date(iso);
    if (isNaN(date.getTime())) return '-';
    const optsByStyle = {
      date: { day: 'numeric', month: 'short', year: 'numeric' },
      short: { day: 'numeric', month: 'short' },
      long: { day: 'numeric', month: 'long', year: 'numeric' },
      datetime: { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' },
      time: { hour: '2-digit', minute: '2-digit' }
    };
    const tz = (window.App && App.user && App.user.timezone) || 'UTC';
    try {
      return new Intl.DateTimeFormat(K.locale(), Object.assign({ timeZone: tz }, optsByStyle[style || 'date'])).format(date);
    } catch (e) {
      return date.toLocaleDateString();
    }
  };

  K.timeAgo = function (iso) {
    if (!iso) return '-';
    const date = new Date(iso);
    if (isNaN(date.getTime())) return '-';
    const diff = Math.round((date.getTime() - Date.now()) / 1000);
    const abs = Math.abs(diff);
    const units = [['year', 31536000], ['month', 2592000], ['week', 604800], ['day', 86400], ['hour', 3600], ['minute', 60]];
    try {
      const rtf = new Intl.RelativeTimeFormat(K.locale(), { numeric: 'auto' });
      for (const [unit, secs] of units) {
        if (abs >= secs) return rtf.format(Math.round(diff / secs), unit);
      }
      return rtf.format(diff, 'second');
    } catch (e) {
      return K.fmtDate(iso, 'datetime');
    }
  };

  K.initials = function (name) {
    const parts = String(name || '?').trim().split(/\s+/).filter(Boolean);
    return ((parts[0] || '?')[0] + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase();
  };

  K.avatar = function (name, color, size) {
    return '<span class="avatar ' + (size === 'lg' ? 'avatar-lg' : size === 'sm' ? 'avatar-sm' : '') + '" style="background:' + K.esc(color || '#0f766e') + '" aria-hidden="true">' + K.esc(K.initials(name)) + '</span>';
  };

  K.statusMeta = function (status) {
    return ({
      draft: { label: 'Draft', cls: 'draft' },
      review: { label: 'In review', cls: 'review' },
      approved: { label: 'Approved', cls: 'approved' },
      published: { label: 'Published', cls: 'published' },
      rejected: { label: 'Rejected', cls: 'rejected' }
    })[status] || { label: status || 'Draft', cls: 'draft' };
  };

  K.statusPill = function (status) {
    const meta = K.statusMeta(status);
    return '<span class="pill pill-' + meta.cls + '"><span class="pill-dot"></span>' + K.esc(meta.label) + '</span>';
  };

  K.rolePill = function (role) {
    const r = String(role || 'user');
    return '<span class="pill pill-role-' + K.esc(r) + '">' + K.esc(r.charAt(0).toUpperCase() + r.slice(1)) + '</span>';
  };

  K.query = function (obj) {
    const params = new URLSearchParams();
    Object.keys(obj || {}).forEach((key) => {
      const value = obj[key];
      if (value !== undefined && value !== null && value !== '' && value !== false) params.set(key, String(value));
    });
    return params.toString();
  };

  K.toast = function (message, type) {
    const root = document.getElementById('toast-root');
    if (!root) return;
    const el = document.createElement('div');
    el.className = 'toast toast-' + (type || 'success');
    el.setAttribute('role', type === 'error' ? 'alert' : 'status');
    el.innerHTML = '<span class="toast-icon">' + K.icon(type === 'error' ? 'alert' : type === 'info' ? 'info' : 'check') + '</span><span class="toast-text"></span>';
    el.querySelector('.toast-text').textContent = message;
    root.appendChild(el);
    window.setTimeout(() => { el.classList.add('toast-out'); window.setTimeout(() => el.remove(), 250); }, type === 'error' ? 5200 : 3600);
  };

  // --- Top loading bar ----------------------------------------------------
  let pending = 0, showTimer;
  const loadBar = (on) => {
    pending = Math.max(0, pending + (on ? 1 : -1));
    let bar = document.getElementById('load-bar');
    if (!bar) {
      bar = document.createElement('div');
      bar.id = 'load-bar';
      bar.setAttribute('aria-hidden', 'true');
      document.body.appendChild(bar);
    }
    if (on && pending === 1) {
      showTimer = window.setTimeout(() => bar.classList.add('active'), 150);
    } else if (!pending) {
      window.clearTimeout(showTimer);
      bar.classList.remove('active');
    }
  };

  K.api = async function (path, options) {
    const quiet = path === '/auth/me'; // background poll, no bar
    if (!quiet) loadBar(true);
    try {
      return await request(path, options);
    } finally {
      if (!quiet) loadBar(false);
    }
  };

  const request = async function (path, options) {
    const opts = options || {};
    const headers = { Accept: 'application/json' };
    let body;
    if (opts.formData) {
      body = opts.formData;
    } else if (opts.body !== undefined) {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(opts.body);
    }
    let response;
    try {
      response = await fetch(BASE + '/api' + path, { method: opts.method || 'GET', credentials: 'same-origin', headers, body });
    } catch (networkError) {
      const error = new Error('Network error. Check your connection and try again.');
      error.code = 'network_error';
      error.status = 0;
      throw error;
    }
    let data = null;
    const text = await response.text();
    if (text) { try { data = JSON.parse(text); } catch (e) { data = null; } }
    if (!response.ok) {
      const info = (data && data.error) || { message: 'Request failed (' + response.status + ').' };
      const error = new Error(info.message || 'Request failed.');
      error.code = info.code || 'request_failed';
      error.status = response.status;
      error.details = info;
      if (response.status === 401 && !path.startsWith('/auth/') && window.KAGHAZ_AUTHED) {
        window.dispatchEvent(new CustomEvent('kaghaz:unauthorized', { detail: info }));
      }
      throw error;
    }
    return data || {};
  };

  K.download = function (path) {
    const a = document.createElement('a');
    a.href = BASE + '/api' + path;
    a.download = '';
    a.style.display = 'none';
    document.body.appendChild(a);
    a.click();
    window.setTimeout(() => a.remove(), 500);
  };

  K.debounce = function (fn, ms) {
    let timer;
    return function () {
      const args = arguments;
      clearTimeout(timer);
      timer = setTimeout(() => fn.apply(this, args), ms);
    };
  };

  // --- Modals -------------------------------------------------------------
  K._modals = [];

  K.modal = function (options) {
    const opts = options || {};
    const backdrop = document.createElement('div');
    backdrop.className = 'modal-backdrop';
    const modal = document.createElement('div');
    modal.className = 'modal' + (opts.size ? ' modal-' + opts.size : '');
    modal.setAttribute('role', 'dialog');
    modal.setAttribute('aria-modal', 'true');
    modal.setAttribute('aria-label', opts.title || 'Dialog');
    modal.tabIndex = -1;
    modal.innerHTML = '<div class="modal-head"><div class="modal-heading"><h2 class="modal-title"></h2><p class="modal-sub" hidden></p></div><button type="button" class="icon-btn modal-close" aria-label="Close dialog">' + K.icon('x') + '</button></div><div class="modal-body"></div>';
    const titleEl = modal.querySelector('.modal-title');
    const subEl = modal.querySelector('.modal-sub');
    const bodyEl = modal.querySelector('.modal-body');
    titleEl.textContent = opts.title || '';
    if (opts.subtitle) { subEl.textContent = opts.subtitle; subEl.hidden = false; }
    if (opts.body instanceof Node) bodyEl.appendChild(opts.body);
    else bodyEl.innerHTML = opts.body || '';

    const previous = document.activeElement;
    const handle = { el: backdrop, modal: modal, body: bodyEl, titleEl: titleEl, subEl: subEl, _open: true };
    handle.setTitle = function (title, subtitle) {
      titleEl.textContent = title || '';
      if (subtitle !== undefined) { subEl.textContent = subtitle || ''; subEl.hidden = !subtitle; }
      modal.setAttribute('aria-label', title || 'Dialog');
    };
    handle.close = function () {
      if (!handle._open) return;
      handle._open = false;
      backdrop.remove();
      K._modals = K._modals.filter((m) => m !== handle);
      if (typeof opts.onClose === 'function') { try { opts.onClose(); } catch (e) { /* ignore */ } }
      if (previous && previous.isConnected && typeof previous.focus === 'function') previous.focus({ preventScroll: true });
    };
    modal.querySelector('.modal-close').addEventListener('click', handle.close);
    backdrop.addEventListener('mousedown', (e) => { if (e.target === backdrop) handle.close(); });
    modal.addEventListener('keydown', (e) => {
      if (e.key !== 'Tab') return;
      const focusables = Array.from(modal.querySelectorAll('a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])')).filter((el) => el.offsetParent !== null);
      if (!focusables.length) return;
      const first = focusables[0];
      const last = focusables[focusables.length - 1];
      if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
      else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
    });
    backdrop.appendChild(modal);
    document.getElementById('modal-root').appendChild(backdrop);
    K._modals.push(handle);
    window.requestAnimationFrame(() => {
      const preferred = modal.querySelector('[autofocus]') || modal.querySelector('.modal-body input:not([type="hidden"]):not([disabled]), .modal-body select:not([disabled]), .modal-body textarea:not([disabled]), .modal-body .btn-primary, .modal-close');
      if (preferred) preferred.focus({ preventScroll: true });
    });
    return handle;
  };

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && K._modals.length) {
      e.preventDefault();
      K._modals[K._modals.length - 1].close();
    }
  });

  K.closeAllModals = function () {
    while (K._modals.length) K._modals[K._modals.length - 1].close();
  };

  K.confirm = function (options) {
    const opts = options || {};
    return new Promise((resolve) => {
      let settled = false;
      const finish = (value) => { if (settled) return; settled = true; resolve(value); };
      const body = '<p class="confirm-text">' + K.esc(opts.message || '').replace(/\n/g, '<br>') + '</p>' +
        '<div class="modal-actions"><button type="button" class="btn btn-secondary" data-confirm-cancel>' + K.esc(opts.cancelLabel || 'Cancel') + '</button>' +
        '<button type="button" class="btn ' + (opts.danger ? 'btn-danger' : 'btn-primary') + '" data-confirm-ok>' + K.esc(opts.confirmLabel || 'Confirm') + '</button></div>';
      const modal = K.modal({
        title: opts.title || 'Please confirm',
        body: body,
        size: 'sm',
        onClose: () => finish(false)
      });
      modal.body.querySelector('[data-confirm-cancel]').addEventListener('click', () => { modal.close(); });
      modal.body.querySelector('[data-confirm-ok]').addEventListener('click', () => { finish(true); modal.close(); });
    });
  };

  K.loadingHtml = function (text) {
    return '<div class="loading-block" role="status"><span class="spinner" aria-hidden="true"></span><span>' + K.esc(text || 'Loading...') + '</span></div>';
  };

  K.skeleton = function (rows) {
    let html = '<div class="skeleton-wrap" aria-hidden="true">';
    for (let i = 0; i < (rows || 4); i++) html += '<div class="skeleton skeleton-row"></div>';
    return html + '</div>';
  };

  K.empty = function (iconName, title, text, actionHtml) {
    return '<div class="empty"><div class="empty-icon">' + K.icon(iconName) + '</div><h3>' + K.esc(title) + '</h3><p>' + K.esc(text || '') + '</p>' + (actionHtml || '') + '</div>';
  };

  K.formError = function (message) {
    return '<div class="alert alert-danger" role="alert">' + K.icon('alert') + '<div>' + K.esc(message) + '</div></div>';
  };

  K.showFormError = function (container, message) {
    if (!container) return;
    let box = container.querySelector('.form-error-box');
    if (!box) {
      box = document.createElement('div');
      box.className = 'form-error-box';
      container.prepend(box);
    }
    box.innerHTML = K.formError(message);
  };

  K.spinnerHtml = '<span class="spinner spinner-sm" aria-hidden="true"></span>';

  K.escapeAttr = K.esc;
  window.K = K;
})();
