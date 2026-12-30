/* Kaghaz DMS - responsive helpers.
   Adds data-label attributes to table cells so CSS can turn wide data tables
   into stacked "cards" on phones. Pure progressive enhancement: if this file
   fails to load the tables simply scroll horizontally. */
(function () {
  'use strict';

  function labelTable(table) {
    if (table.dataset.labelled === '1') return;
    const heads = Array.prototype.map.call(table.querySelectorAll('thead th'), (th) => (th.textContent || '').trim());
    if (!heads.length) return;
    let ok = true;
    table.querySelectorAll('tbody tr').forEach((tr) => {
      const cells = tr.children;
      if (cells.length !== heads.length) { ok = false; return; }
      for (let i = 0; i < cells.length; i++) cells[i].setAttribute('data-label', heads[i]);
    });
    if (ok) { table.classList.add('is-stackable'); }
    table.dataset.labelled = '1';
  }

  function scan(root) {
    (root || document).querySelectorAll('table.data-table').forEach(labelTable);
  }

  let queued = false;
  function schedule() {
    if (queued) return;
    queued = true;
    (window.requestAnimationFrame || setTimeout)(function () { queued = false; scan(); });
  }

  function start() {
    scan();
    const target = document.getElementById('app') || document.body;
    new MutationObserver(function (muts) {
      for (let i = 0; i < muts.length; i++) {
        if (muts[i].addedNodes && muts[i].addedNodes.length) { schedule(); return; }
      }
    }).observe(target, { childList: true, subtree: true });
    const modalRoot = document.getElementById('modal-root');
    if (modalRoot) new MutationObserver(schedule).observe(modalRoot, { childList: true, subtree: true });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();

  // Keep the drawer from staying "open" when the window is resized/rotated to a desktop width.
  window.addEventListener('resize', function () {
    if (window.innerWidth > 960) {
      const sb = document.getElementById('sidebar');
      if (sb && sb.classList.contains('open') && window.App && typeof window.App.closeSidebar === 'function') window.App.closeSidebar();
    }
  });
})();
