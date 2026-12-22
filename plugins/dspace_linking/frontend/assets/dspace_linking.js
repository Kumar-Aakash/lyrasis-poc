/*
 * DSpace Linking (spec A1-2 v0.8) - staff interface behaviour.
 * Mode A: debounced typeahead per child row (ARIA combobox + listbox).
 * Mode B: collection-scoped search; drag a result onto a row, or use the
 *         "Link to" select + button (keyboard path for every drag action).
 * Nothing is written until the host record is saved; the selection lives in a hidden
 * input named dspace_linking[links][<archival object uri>].
 * Unofficial pre-bid prototype by TechTose. Not affiliated with Lyrasis or ArchivesSpace.
 */
(function () {
  'use strict';

  function fmt(s, vars) {
    return String(s || '').replace(/%\{(\w+)\}/g, function (_, k) { return vars && k in vars ? vars[k] : ''; });
  }

  function getJSON(url, params) {
    var q = Object.keys(params || {}).map(function (k) {
      return encodeURIComponent(k) + '=' + encodeURIComponent(params[k]);
    }).join('&');
    return fetch(url + (q ? '?' + q : ''), { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
      .then(function (r) { return r.json().then(function (b) { return { ok: r.ok, status: r.status, body: b }; }); });
  }

  function el(tag, attrs, text) {
    var e = document.createElement(tag);
    Object.keys(attrs || {}).forEach(function (k) { e.setAttribute(k, attrs[k]); });
    if (text != null) e.textContent = text;
    return e;
  }

  function notifyChange(input) {
    if (window.jQuery) { window.jQuery(input).trigger('change'); }
    else { input.dispatchEvent(new Event('change', { bubbles: true })); }
  }

  function describe(r) {
    return [r.name, r.date, r.handle ? 'hdl ' + r.handle : null].filter(Boolean).join(' · ');
  }

  function Section(root) {
    this.root = root;
    this.t = JSON.parse(root.getAttribute('data-i18n') || '{}');
    this.searchUrl = root.getAttribute('data-search-url');
    this.collectionsUrl = root.getAttribute('data-collections-url');
    this.debounce = parseInt(root.getAttribute('data-debounce-ms'), 10) || 300;
    this.live = root.querySelector('[data-dl-live]');
    this.rows = Array.prototype.slice.call(root.querySelectorAll('[data-dl-row]'));
    this.rows.forEach(this.bindRow, this);
    this.bindSearch();
    this.loadCollections();
  }

  Section.prototype.say = function (msg) {
    var live = this.live;
    live.textContent = '';
    window.setTimeout(function () { live.textContent = msg; }, 50);
  };

  // ---- Provisional selection -------------------------------------------------------
  Section.prototype.select = function (row, item, opts) {
    var value = row.querySelector('[data-dl-value]');
    if (opts && opts.rejectIfSet && value.value) { // ES-08
      this.say(fmt(this.t.rejected, { row: row.getAttribute('data-label') }));
      row.classList.add('dl-row--rejected');
      window.setTimeout(function () { row.classList.remove('dl-row--rejected'); }, 1200);
      return false;
    }
    value.value = item.dspace_item_href;
    var token = row.querySelector('[data-dl-token]');
    token.querySelector('[data-dl-token-text]').textContent = describe(item);
    token.hidden = false;
    var input = row.querySelector('[data-dl-input]');
    input.hidden = true;
    this.closeList(row);
    notifyChange(value); // lets ArchivesSpace notice the form is dirty
    this.say(fmt(this.t.selected, { title: item.name, row: row.getAttribute('data-label') }));
    row.querySelector('[data-dl-clear]').focus();
    return true;
  };

  Section.prototype.clear = function (row) { // BS-06
    var value = row.querySelector('[data-dl-value]');
    value.value = '';
    row.querySelector('[data-dl-token]').hidden = true;
    var input = row.querySelector('[data-dl-input]');
    input.hidden = false;
    input.value = '';
    notifyChange(value);
    this.say(fmt(this.t.cleared, { row: row.getAttribute('data-label') }));
    input.focus();
  };

  // ---- Mode A: typeahead -----------------------------------------------------------
  Section.prototype.bindRow = function (row) {
    var self = this;
    var input = row.querySelector('[data-dl-input]');
    var list = row.querySelector('[data-dl-list]');
    var timer = null;
    var seq = 0;
    row._results = [];
    row._active = -1;

    input.addEventListener('input', function () {
      window.clearTimeout(timer);
      var q = input.value.trim();
      if (!q) { self.closeList(row); return; }
      timer = window.setTimeout(function () {
        var mine = ++seq;
        getJSON(self.searchUrl, { q: q, mode: 'typeahead' }).then(function (res) {
          if (mine !== seq) return; // a newer search is on its way
          if (!res.ok) { self.renderList(row, [], res.body.error || self.t.error); return; }
          self.renderList(row, res.body.results || []);
        }).catch(function () { self.renderList(row, [], self.t.error); });
      }, self.debounce);
    });

    input.addEventListener('keydown', function (e) {
      var n = row._results.length;
      if (e.key === 'Enter') { // never submit the record form from here
        e.preventDefault();
        if (row._active >= 0 && n) self.select(row, row._results[row._active]);
      } else if (e.key === 'ArrowDown' && n) {
        e.preventDefault(); self.activate(row, (row._active + 1) % n);
      } else if (e.key === 'ArrowUp' && n) {
        e.preventDefault(); self.activate(row, (row._active - 1 + n) % n);
      } else if (e.key === 'Escape') {
        self.closeList(row);
      }
    });
    input.addEventListener('blur', function () {
      window.setTimeout(function () { self.closeList(row); }, 200);
    });

    list.addEventListener('mousedown', function (e) { e.preventDefault(); });
    list.addEventListener('click', function (e) {
      var opt = e.target.closest('[role="option"]');
      if (opt) self.select(row, row._results[parseInt(opt.getAttribute('data-index'), 10)]);
    });

    row.querySelector('[data-dl-clear]').addEventListener('click', function () { self.clear(row); });

    // Mode B drop target (BS-08). Rejected when the row already has a link (ES-08).
    var drop = row.querySelector('[data-dl-drop]');
    drop.addEventListener('dragover', function (e) { e.preventDefault(); drop.classList.add('dl-drop--over'); });
    drop.addEventListener('dragleave', function () { drop.classList.remove('dl-drop--over'); });
    drop.addEventListener('drop', function (e) {
      e.preventDefault();
      drop.classList.remove('dl-drop--over');
      var data = e.dataTransfer.getData('application/x-dspace-item') || e.dataTransfer.getData('text/plain');
      try { self.select(row, JSON.parse(data), { rejectIfSet: true }); } catch (err) { /* not ours */ }
    });
  };

  Section.prototype.renderList = function (row, results, error) {
    var list = row.querySelector('[data-dl-list]');
    var input = row.querySelector('[data-dl-input]');
    list.innerHTML = '';
    row._results = results;
    row._active = -1;
    if (error || !results.length) { // ES-02: empty dropdown, nothing written
      list.appendChild(el('li', { 'class': 'dl-option dl-option--empty', 'role': 'presentation' }, error || this.t.no_results));
    }
    results.forEach(function (r, i) {
      var li = el('li', { 'class': 'dl-option', 'role': 'option', 'id': list.id + '_' + i,
                          'data-index': String(i), 'aria-selected': 'false' });
      li.appendChild(el('span', { 'class': 'dl-option-title' }, r.name));
      li.appendChild(el('span', { 'class': 'dl-option-meta' }, [r.author, r.date, r.handle].filter(Boolean).join(' · ')));
      list.appendChild(li);
    });
    list.hidden = false;
    input.setAttribute('aria-expanded', 'true');
    this.say(error || fmt(this.t.results_count, { count: results.length }));
  };

  Section.prototype.activate = function (row, i) {
    var list = row.querySelector('[data-dl-list]');
    var opts = list.querySelectorAll('[role="option"]');
    Array.prototype.forEach.call(opts, function (o, j) { o.setAttribute('aria-selected', j === i ? 'true' : 'false'); });
    row._active = i;
    row.querySelector('[data-dl-input]').setAttribute('aria-activedescendant', list.id + '_' + i);
    if (opts[i]) opts[i].scrollIntoView({ block: 'nearest' });
  };

  Section.prototype.closeList = function (row) {
    var list = row.querySelector('[data-dl-list]');
    var input = row.querySelector('[data-dl-input]');
    list.hidden = true;
    input.setAttribute('aria-expanded', 'false');
    input.removeAttribute('aria-activedescendant');
  };

  // ---- Mode B: collection search ---------------------------------------------------
  Section.prototype.loadCollections = function () {
    var self = this;
    var select = this.root.querySelector('[data-dl-collection]');
    if (!select) return;
    getJSON(this.collectionsUrl, {}).then(function (res) {
      select.innerHTML = '';
      select.appendChild(el('option', { value: '' }, self.t.choose_collection));
      if (!res.ok) { self.showCollectionError(res.body.error || self.t.error); return; }
      (res.body.collections || []).forEach(function (c) {
        select.appendChild(el('option', { value: c.uuid }, c.label));
      });
    }).catch(function () { self.showCollectionError(self.t.error); });
  };

  Section.prototype.showCollectionError = function (msg) {
    var e = this.root.querySelector('[data-dl-collection-error]');
    e.textContent = msg;
    e.hidden = !msg;
    this.root.querySelector('[data-dl-collection]').setAttribute('aria-invalid', msg ? 'true' : 'false');
  };

  Section.prototype.bindSearch = function () {
    var self = this;
    var btn = this.root.querySelector('[data-dl-search]');
    if (!btn) return;
    var query = this.root.querySelector('[data-dl-query]');
    query.addEventListener('keydown', function (e) {
      if (e.key === 'Enter') { e.preventDefault(); btn.click(); }
    });
    btn.addEventListener('click', function () {
      var scope = self.root.querySelector('[data-dl-collection]').value;
      if (!scope) { // ES-03: validation error, no search call
        self.showCollectionError(self.t.collection_required);
        self.root.querySelector('[data-dl-collection]').focus();
        return;
      }
      self.showCollectionError('');
      var results = self.root.querySelector('[data-dl-results]');
      results.innerHTML = '';
      results.appendChild(el('li', { 'class': 'dl-result dl-result--empty' }, self.t.searching));
      getJSON(self.searchUrl, { q: query.value.trim() || '*', scope: scope, mode: 'collection' }).then(function (res) {
        self.renderResults(res.ok ? (res.body.results || []) : [], res.ok ? null : (res.body.error || self.t.error));
      }).catch(function () { self.renderResults([], self.t.error); });
    });
  };

  Section.prototype.renderResults = function (items, error) {
    var self = this;
    var results = this.root.querySelector('[data-dl-results]');
    results.innerHTML = '';
    if (error || !items.length) {
      results.appendChild(el('li', { 'class': 'dl-result dl-result--empty' }, error || this.t.no_results));
      return;
    }
    items.forEach(function (item, i) {
      var li = el('li', { 'class': 'dl-result', 'draggable': 'true', 'title': self.t.drag_hint });
      li.addEventListener('dragstart', function (e) {
        e.dataTransfer.setData('application/x-dspace-item', JSON.stringify(item));
        e.dataTransfer.setData('text/plain', JSON.stringify(item));
        e.dataTransfer.effectAllowed = 'link';
      });
      var text = el('div', { 'class': 'dl-result-text' });
      text.appendChild(el('span', { 'class': 'dl-option-title' }, item.name));
      text.appendChild(el('span', { 'class': 'dl-option-meta' }, [item.author, item.date, item.handle].filter(Boolean).join(' · ')));
      li.appendChild(text);

      // Keyboard path for the drag action.
      var id = self.root.id + '_linkto_' + i;
      var wrap = el('div', { 'class': 'dl-linkto' });
      wrap.appendChild(el('label', { 'for': id, 'class': 'sr-only' }, self.t.link_to + ': ' + item.name));
      var sel = el('select', { id: id, 'class': 'form-control form-control-sm' });
      sel.appendChild(el('option', { value: '' }, self.t.link_to + '…'));
      self.rows.forEach(function (row, j) {
        sel.appendChild(el('option', { value: String(j) }, row.getAttribute('data-label')));
      });
      var go = el('button', { type: 'button', 'class': 'btn btn-sm btn-default' }, self.t.link_button);
      go.addEventListener('click', function () {
        if (sel.value === '') { sel.focus(); self.say(self.t.choose_row); return; }
        self.select(self.rows[parseInt(sel.value, 10)], item, { rejectIfSet: true });
      });
      wrap.appendChild(sel);
      wrap.appendChild(go);
      li.appendChild(wrap);
      results.appendChild(li);
    });
    this.say(fmt(this.t.results_count, { count: items.length }));
  };

  function init(container) {
    var scope = container && container.querySelectorAll ? container : document;
    Array.prototype.forEach.call(scope.querySelectorAll('[data-dl-section]'), function (root) {
      if (root._dl) return;
      root._dl = new Section(root);
    });
  }

  document.addEventListener('DOMContentLoaded', function () { init(document); });
  if (window.jQuery) {
    jQuery(document).on('loadedrecordform.aspace', function (e, $c) { init($c && $c[0] ? $c[0] : document); });
  }
  // Forms loaded by the tree arrive by AJAX; catch them as they appear.
  new MutationObserver(function () { init(document); }).observe(document.documentElement, { childList: true, subtree: true });
  window.DspaceLinking = { init: init, fmt: fmt };
})();
