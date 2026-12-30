/* Kaghaz DMS - mobile-safe PDF viewer.
 *
 * Mobile Chrome / Android WebView / iOS cannot show a PDF inside an <iframe>, <embed> or <object>
 * (you only get a "sad file" icon). This viewer downloads the (already authorised) PDF with fetch()
 * and draws each page onto a <canvas> with pdf.js, so it behaves the same on phone and desktop.
 *
 * Usage:  K.PdfViewer.mountAll(rootElement)   // mounts every <div class="pdf-viewer" data-pdf-url="...">
 */
(function () {
  'use strict';

  const K = window.K;
  if (!K) return;

  const BASE = (window.__KAGHAZ__ && window.__KAGHAZ__.base) || '';
  const PDFJS_VERSION = '3.11.174';
  const LIB_URL = BASE + '/assets/vendor/pdfjs/pdf.min.js?v=' + PDFJS_VERSION;
  const WORKER_URL = BASE + '/assets/vendor/pdfjs/pdf.worker.min.js?v=' + PDFJS_VERSION;
  const MAX_CANVAS_PIXELS = 12e6;   // keep well under mobile browser canvas limits
  const MIN_ZOOM = 1, MAX_ZOOM = 3, ZOOM_STEP = 0.5;

  const active = new Set();
  let libPromise = null;

  function loadLib() {
    if (window.pdfjsLib) {
      window.pdfjsLib.GlobalWorkerOptions.workerSrc = WORKER_URL;
      return Promise.resolve(window.pdfjsLib);
    }
    if (libPromise) return libPromise;
    libPromise = new Promise((resolve, reject) => {
      const s = document.createElement('script');
      s.src = LIB_URL;
      s.async = true;
      s.onload = () => {
        if (!window.pdfjsLib) { reject(new Error('PDF engine did not initialise.')); return; }
        window.pdfjsLib.GlobalWorkerOptions.workerSrc = WORKER_URL;
        resolve(window.pdfjsLib);
      };
      s.onerror = () => reject(new Error('Could not load the PDF engine.'));
      document.head.appendChild(s);
    }).catch((err) => { libPromise = null; throw err; });
    return libPromise;
  }

  async function fetchPdf(url) {
    let res;
    try {
      res = await fetch(url, { credentials: 'same-origin', cache: 'no-store' });
    } catch (e) {
      throw new Error('Network error. Check your connection and try again.');
    }
    const type = (res.headers.get('content-type') || '').toLowerCase();
    if (!res.ok || type.indexOf('json') !== -1) {
      let msg = 'The file could not be loaded (' + res.status + ').';
      try { const j = await res.json(); if (j && j.error && j.error.message) msg = j.error.message; } catch (e) { /* keep default */ }
      throw new Error(msg);
    }
    return res.arrayBuffer();
  }

  function mount(root) {
    if (root.__pdfMounted) return;
    root.__pdfMounted = true;
    const url = root.getAttribute('data-pdf-url');
    if (!url) return;

    root.innerHTML =
      '<div class="pdf-toolbar" hidden>' +
        '<span class="pdf-page-info" aria-live="polite"></span>' +
        '<span class="pdf-zoom">' +
          '<button type="button" class="pdf-btn" data-pdf-zoom="out" aria-label="Zoom out">&minus;</button>' +
          '<span class="pdf-zoom-level">100%</span>' +
          '<button type="button" class="pdf-btn" data-pdf-zoom="in" aria-label="Zoom in">+</button>' +
        '</span>' +
      '</div>' +
      '<div class="pdf-scroll" tabindex="0"><div class="pdf-pages"></div></div>' +
      '<div class="pdf-status" role="status"></div>';

    const toolbar = root.querySelector('.pdf-toolbar');
    const info = root.querySelector('.pdf-page-info');
    const zoomLabel = root.querySelector('.pdf-zoom-level');
    const scroller = root.querySelector('.pdf-scroll');
    const pagesEl = root.querySelector('.pdf-pages');
    const statusEl = root.querySelector('.pdf-status');

    const state = { pdf: null, pages: [], zoom: 1, gen: 0, destroyed: false, observer: null, raf: 0, aspect: 1.414 };
    const viewer = { root, destroy };
    active.add(viewer);

    function setStatus(html) { statusEl.innerHTML = html || ''; statusEl.hidden = !html; }

    function showError(message) {
      toolbar.hidden = true;
      pagesEl.innerHTML = '';
      scroller.hidden = true;
      setStatus(
        '<div class="pdf-error">' + K.icon('alert') +
        '<div><strong>Could not show this PDF here.</strong><span>' + K.esc(message || 'Unknown error.') + '</span>' +
        '<div class="pdf-error-actions">' +
          '<button type="button" class="btn btn-secondary btn-sm" data-pdf-retry>Try again</button>' +
          '<a class="btn btn-ghost btn-sm" href="' + K.esc(url) + '" target="_blank" rel="noopener">Open in new tab</a>' +
        '</div></div></div>'
      );
      const retry = statusEl.querySelector('[data-pdf-retry]');
      if (retry) retry.addEventListener('click', () => { destroy(); root.__pdfMounted = false; mount(root); });
    }

    function destroy() {
      state.destroyed = true;
      state.gen++;
      active.delete(viewer);
      if (state.observer) { state.observer.disconnect(); state.observer = null; }
      if (state.raf) cancelAnimationFrame(state.raf);
      state.pages.forEach((p) => { if (p.task) { try { p.task.cancel(); } catch (e) { /* ignore */ } } });
      if (state.pdf) { try { state.pdf.destroy(); } catch (e) { /* ignore */ } state.pdf = null; }
      state.pages = [];
    }

    function cssWidth() {
      // Usable page width: scroller width minus its horizontal padding.
      const cs = window.getComputedStyle(scroller);
      const pad = (parseFloat(cs.paddingLeft) || 0) + (parseFloat(cs.paddingRight) || 0);
      return Math.max(200, scroller.clientWidth - pad);
    }

    function sizePlaceholder(entry, aspect) {
      const w = Math.floor(cssWidth() * state.zoom);
      entry.el.style.width = w + 'px';
      entry.el.style.height = Math.floor(w * aspect) + 'px';
    }

    function releasePage(entry) {
      if (entry.task) { try { entry.task.cancel(); } catch (e) { /* ignore */ } entry.task = null; }
      if (entry.canvas) { entry.canvas.width = 0; entry.canvas.height = 0; entry.canvas.remove(); entry.canvas = null; }
      entry.rendered = false;
      entry.renderedZoom = 0;
    }

    async function renderPage(entry) {
      if (state.destroyed || !root.isConnected) { destroy(); return; }
      if (entry.rendered && entry.renderedZoom === state.zoom) return;
      if (entry.busy) return;
      entry.busy = true;
      const gen = state.gen;
      try {
        const page = await state.pdf.getPage(entry.n);
        if (gen !== state.gen) return;
        const base = page.getViewport({ scale: 1 });
        const fit = (cssWidth() * state.zoom) / base.width;
        let dpr = Math.min(window.devicePixelRatio || 1, 2);
        while (dpr > 1 && base.width * fit * dpr * base.height * fit * dpr > MAX_CANVAS_PIXELS) dpr -= 0.5;
        const vp = page.getViewport({ scale: fit * dpr });
        const canvas = document.createElement('canvas');
        canvas.width = Math.floor(vp.width);
        canvas.height = Math.floor(vp.height);
        canvas.style.width = Math.floor(vp.width / dpr) + 'px';
        canvas.style.height = Math.floor(vp.height / dpr) + 'px';
        const ctx = canvas.getContext('2d', { alpha: false });
        ctx.fillStyle = '#fff';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        entry.task = page.render({ canvasContext: ctx, viewport: vp });
        await entry.task.promise;
        if (gen !== state.gen) return;
        entry.task = null;
        if (entry.canvas) entry.canvas.remove();
        entry.canvas = canvas;
        entry.el.classList.remove('pdf-page-loading');
        entry.el.style.width = canvas.style.width;
        entry.el.style.height = canvas.style.height;
        entry.el.appendChild(canvas);
        entry.rendered = true;
        entry.renderedZoom = state.zoom;
        page.cleanup();
      } catch (err) {
        entry.task = null;
        if (err && err.name === 'RenderingCancelledException') return;
        if (gen === state.gen && !entry.errored) {
          entry.errored = true;
          entry.el.classList.add('pdf-page-error');
          entry.el.textContent = 'Page ' + entry.n + ' could not be drawn.';
        }
      } finally {
        entry.busy = false;
      }
    }

    function observe() {
      if (state.observer) state.observer.disconnect();
      if (!('IntersectionObserver' in window)) {
        state.pages.forEach(renderPage);
        return;
      }
      const freeFar = state.pages.length > 10;
      state.observer = new IntersectionObserver((entries) => {
        entries.forEach((e) => {
          const entry = e.target.__pdfEntry;
          if (!entry) return;
          if (e.isIntersecting) renderPage(entry);
          else if (freeFar && entry.rendered) releasePage(entry);
        });
      }, { root: scroller, rootMargin: '700px 0px' });
      state.pages.forEach((p) => state.observer.observe(p.el));
    }

    function updatePageInfo() {
      state.raf = 0;
      if (!state.pages.length) return;
      const probe = scroller.scrollTop + scroller.clientHeight / 3;
      let current = 1;
      for (let i = 0; i < state.pages.length; i++) {
        if (state.pages[i].el.offsetTop <= probe) current = i + 1; else break;
      }
      info.textContent = 'Page ' + current + ' / ' + state.pages.length;
    }

    function applyZoom(next) {
      const z = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, next));
      if (z === state.zoom) return;
      const ratio = scroller.scrollHeight ? scroller.scrollTop / scroller.scrollHeight : 0;
      state.zoom = z;
      state.gen++;
      zoomLabel.textContent = Math.round(z * 100) + '%';
      state.pages.forEach((p) => {
        if (p.task) { try { p.task.cancel(); } catch (e) { /* ignore */ } p.task = null; }
        p.busy = false;
        sizePlaceholder(p, p.aspect);
      });
      scroller.scrollTop = ratio * scroller.scrollHeight;
      observe();
      updatePageInfo();
    }

    async function run() {
      setStatus('<div class="pdf-loading"><span class="pdf-spinner" aria-hidden="true"></span>Loading PDF&hellip;</div>');
      try {
        const [lib, buffer] = await Promise.all([loadLib(), fetchPdf(url)]);
        if (state.destroyed || !root.isConnected) { destroy(); return; }
        const task = lib.getDocument({
          data: new Uint8Array(buffer),
          isEvalSupported: false,     // the app CSP has no 'unsafe-eval'
          useSystemFonts: true,
        });
        state.pdf = await task.promise;
        if (state.destroyed) { destroy(); return; }

        const first = await state.pdf.getPage(1);
        const vp = first.getViewport({ scale: 1 });
        state.aspect = vp.height / vp.width;
        first.cleanup();

        pagesEl.innerHTML = '';
        for (let n = 1; n <= state.pdf.numPages; n++) {
          const el = document.createElement('div');
          el.className = 'pdf-page pdf-page-loading';
          el.setAttribute('data-page', String(n));
          const entry = { n, el, aspect: state.aspect, canvas: null, task: null, busy: false, rendered: false, renderedZoom: 0, errored: false };
          el.__pdfEntry = entry;
          pagesEl.appendChild(el);
          sizePlaceholder(entry, entry.aspect);
          state.pages.push(entry);
        }
        setStatus('');
        toolbar.hidden = false;
        zoomLabel.textContent = '100%';
        observe();
        updatePageInfo();
      } catch (err) {
        if (state.destroyed) return;
        let msg = (err && err.message) || 'Unknown error.';
        if (err && err.name === 'PasswordException') msg = 'This PDF is password-protected.';
        else if (err && err.name === 'InvalidPDFException') msg = 'The file is not a valid PDF.';
        showError(msg);
      }
    }

    root.querySelectorAll('[data-pdf-zoom]').forEach((btn) => {
      btn.addEventListener('click', () => applyZoom(state.zoom + (btn.getAttribute('data-pdf-zoom') === 'in' ? ZOOM_STEP : -ZOOM_STEP)));
    });
    scroller.addEventListener('scroll', () => { if (!state.raf) state.raf = requestAnimationFrame(updatePageInfo); }, { passive: true });

    let lastWidth = scroller.clientWidth;
    const onResize = () => {
      if (state.destroyed || !root.isConnected) { window.removeEventListener('resize', onResize); return; }
      if (!state.pages.length || Math.abs(scroller.clientWidth - lastWidth) < 4) return;
      lastWidth = scroller.clientWidth;
      state.gen++;
      state.pages.forEach((p) => { if (p.task) { try { p.task.cancel(); } catch (e) { /* ignore */ } p.task = null; } p.busy = false; p.rendered = false; sizePlaceholder(p, p.aspect); });
      observe();
    };
    window.addEventListener('resize', onResize);

    run();
  }

  K.PdfViewer = {
    mountAll: function (scope) {
      // Drop viewers whose DOM has been replaced (tab switch, modal closed).
      active.forEach((v) => { if (!v.root.isConnected) v.destroy(); });
      (scope || document).querySelectorAll('.pdf-viewer[data-pdf-url]').forEach(mount);
    },
    prune: function () {
      active.forEach((v) => { if (!v.root.isConnected) v.destroy(); });
    },
  };
})();
