/* SWORD Deposit, Mode A (spec A3-4 v0.12, BS04 and ES01-ES04).
 * Adds "Upload File Version" next to "Add File Version" in the Create Digital Object
 * form, but only when that form is opened inside the linker modal from a Resource or
 * Archival Object (A-21: never on the standalone Digital Object screen).
 * After a deposit it fills the Digital Object Identifier and adds a File Version with
 * the public item URL. Nothing is saved until the user selects "Create and Link".
 * Unofficial pre-bid prototype by TechTose. Fictional data. */
(function () {
  'use strict';

  var cfgEl = document.getElementById('sword-deposit-config');
  if (!cfgEl) { return; }
  var CFG = JSON.parse(cfgEl.textContent);
  var T = CFG.i18n || {};
  var HOST_RE = /^\/repositories\/\d+\/(archival_objects|resources)\/\d+$/;
  var statusPromise = null;
  var uid = 0;

  function t(key, vars) {
    var s = T[key] || key;
    Object.keys(vars || {}).forEach(function (k) { s = s.split('%{' + k + '}').join(vars[k]); });
    return s;
  }

  function csrfToken() {
    var m = document.querySelector('meta[name="csrf-token"]');
    return m ? m.getAttribute('content') : '';
  }

  function notifyChange(el) {
    el.dispatchEvent(new Event('change', { bubbles: true }));
    if (window.jQuery) { window.jQuery(el).trigger('change'); }
  }

  // The Resource or AO form that owns the modal (outside the modal itself).
  function hostRef(modal) {
    var forms = document.querySelectorAll('form[data-update-monitor-record-uri]');
    for (var i = 0; i < forms.length; i++) {
      if (modal.contains(forms[i])) { continue; }
      var uri = forms[i].getAttribute('data-update-monitor-record-uri');
      if (HOST_RE.test(uri)) { return uri; }
    }
    return null;
  }

  function loadStatus() {
    if (!statusPromise) {
      statusPromise = fetch(CFG.base + '/status', { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
        .then(function (r) { return r.json(); })
        .catch(function () { statusPromise = null; return { enabled: false, message: t('network_error') }; });
    }
    return statusPromise;
  }

  function el(tag, attrs, text) {
    var e = document.createElement(tag);
    Object.keys(attrs || {}).forEach(function (k) { e.setAttribute(k, attrs[k]); });
    if (text) { e.textContent = text; }
    return e;
  }

  function addFileVersionRow(section, addBtn) {
    var list = function () { return section.querySelectorAll('.subrecord-form-list > li'); };
    // Reuse an empty File Version row if the user (or ArchivesSpace) already added one,
    // so the form never ends up with a blank required File URI.
    var rows0 = list();
    for (var i = 0; i < rows0.length; i++) {
      var u = rows0[i].querySelector('[name$="[file_uri]"]');
      if (u && !u.value.trim()) { return rows0[i]; }
    }
    var before = rows0.length;
    addBtn.click();
    var rows = list();
    return rows.length > before ? rows[rows.length - 1] : null;
  }

  function enhance(section, modal) {
    if (section.getAttribute('data-sword-deposit') === 'done') { return; }
    var heading = section.querySelector('.subrecord-form-heading');
    var addBtn = heading && heading.querySelector('button');
    var host = hostRef(modal);
    if (!addBtn || !host) { return; }
    section.setAttribute('data-sword-deposit', 'done');
    var form = section.closest('form');
    var n = ++uid;

    var btn = el('button', { type: 'button', 'class': 'btn btn-sm btn-default sword-deposit-btn', 'aria-describedby': 'sword-msg-' + n }, t('button'));
    addBtn.parentNode.insertBefore(btn, addBtn);
    var panel = el('div', { 'class': 'sword-deposit-panel' });
    var colWrap = el('div', { 'class': 'sword-deposit-collection', hidden: 'hidden' });
    var colLabel = el('label', { 'for': 'sword-col-' + n }, t('collection_label'));
    var colSel = el('select', { id: 'sword-col-' + n, 'class': 'form-control form-control-sm' });
    colWrap.appendChild(colLabel); colWrap.appendChild(colSel);
    var fileInput = el('input', { type: 'file', 'class': 'sword-deposit-file', 'aria-label': t('file_label'), tabindex: '-1', hidden: 'hidden' });
    var msg = el('p', { id: 'sword-msg-' + n, 'class': 'sword-deposit-msg', 'aria-live': 'polite' });
    var retryBtn = el('button', { type: 'button', 'class': 'btn btn-sm btn-default', hidden: 'hidden' }, t('retry'));
    panel.appendChild(colWrap); panel.appendChild(fileInput); panel.appendChild(msg); panel.appendChild(retryBtn);
    heading.parentNode.insertBefore(panel, heading.nextSibling);

    var state = { status: null, file: null, busy: false };
    btn.setAttribute('aria-disabled', 'true');
    msg.textContent = t('checking');

    loadStatus().then(function (st) {
      state.status = st;
      if (!st.enabled) {
        // ES01: visible but disabled, with the reason as a tooltip and as text.
        btn.setAttribute('title', t('not_configured_tooltip'));
        msg.textContent = st.message || t('not_configured_tooltip');
        return;
      }
      btn.removeAttribute('aria-disabled');
      msg.textContent = '';
      if (st.accept) { fileInput.setAttribute('accept', st.accept); }
      var cols = st.collections || [];
      if (cols.length > 1 || !st.default_collection_href) {
        if (cols.length !== 1) { colSel.appendChild(el('option', { value: '' }, t('collection_placeholder'))); }
        cols.forEach(function (c) {
          var o = el('option', { value: c.href }, c.title);
          if (c.href === st.default_collection_href) { o.selected = true; }
          colSel.appendChild(o);
        });
        colWrap.hidden = false;
      }
    });

    function setError(text, canRetry) {
      msg.className = 'sword-deposit-msg sword-deposit-error';
      msg.setAttribute('role', 'alert');
      msg.textContent = text;
      retryBtn.hidden = !canRetry;
    }

    function chosenCollection() {
      return colWrap.hidden ? (state.status.default_collection_href || '') : colSel.value;
    }

    btn.addEventListener('click', function (e) {
      // ArchivesSpace treats any button in a sub-record heading as "add a row". Stop the
      // click here so this button only opens the file chooser (seen in headless Chromium:
      // without this the form got an extra empty File Version row).
      e.preventDefault();
      e.stopPropagation();
      e.stopImmediatePropagation();
      if (btn.getAttribute('aria-disabled') === 'true' || state.busy) { return; }
      if (!colWrap.hidden && !colSel.value) {
        setError(t('collection_required'), false);
        colSel.focus();
        return;
      }
      fileInput.value = '';
      fileInput.click();
    });

    fileInput.addEventListener('change', function () {
      if (fileInput.files && fileInput.files[0]) { send(fileInput.files[0]); }
    });
    retryBtn.addEventListener('click', function () { if (state.file) { send(state.file); } });

    function send(file) {
      var max = (state.status.max_file_size_mb || 0) * 1024 * 1024;
      if (max && file.size > max) { setError(t('too_large', { max: state.status.max_file_size_mb }), false); return; }
      state.file = file;
      state.busy = true;
      retryBtn.hidden = true;
      msg.removeAttribute('role');
      msg.className = 'sword-deposit-msg';
      msg.textContent = t('uploading', { file: file.name });
      btn.setAttribute('aria-busy', 'true');
      btn.textContent = t('button_busy');

      var body = new FormData();
      body.append('file', file);
      body.append('host_ref', hostRef(modal) || '');
      body.append('collection_href', chosenCollection());
      fetch(CFG.base + '/deposit', {
        method: 'POST', body: body, credentials: 'same-origin',
        headers: { 'X-CSRF-Token': csrfToken(), 'X-Requested-With': 'XMLHttpRequest', 'Accept': 'application/json' }
      }).then(function (r) { return r.json(); })
        .then(function (r) { onResult(r, file); })
        .catch(function () { setError(t('network_error'), true); })
        .then(function () {
          state.busy = false;
          btn.removeAttribute('aria-busy');
          btn.textContent = t('button');
        });
    }

    function onResult(r, file) {
      if (r.status !== 'ok') { setError(r.error, !!r.retry); return; }   // ES02, ES03, ES04
      var idInput = form.querySelector('[name$="[digital_object_id]"]');
      if (idInput) { idInput.value = r.identifier; notifyChange(idInput); }
      var row = addFileVersionRow(section, addBtn);
      if (row) {
        var uri = row.querySelector('[name$="[file_uri]"]');
        if (uri) { uri.value = r.file_uri; notifyChange(uri); }
        var pub = row.querySelector('input[type="checkbox"][name$="[publish]"]');
        if (pub) { pub.checked = true; notifyChange(pub); }
      }
      state.file = null;
      msg.className = 'sword-deposit-msg sword-deposit-ok';
      msg.textContent = t('success', { file: file.name, url: r.file_uri });
    }
  }

  function scan(root) {
    var modals = (root || document).querySelectorAll('.modal');
    if (root && root.classList && root.classList.contains('modal')) { modals = [root]; }
    Array.prototype.forEach.call(modals, function (modal) {
      modal.querySelectorAll('.linker-container section[data-object-name="file_version"]').forEach(function (s) {
        enhance(s, modal);
      });
    });
  }

  function start() {
    scan(document);
    if (window.jQuery) {
      window.jQuery(document).on('loadedrecordform.aspace', function (_e, $c) {
        scan($c && $c[0] ? ($c[0].closest('.modal') || $c[0]) : document);
      });
    }
    new MutationObserver(function () { scan(document); }).observe(document.body, { childList: true, subtree: true });
  }

  if (document.readyState === 'loading') { document.addEventListener('DOMContentLoaded', start); } else { start(); }
})();
