// SPDX-License-Identifier: ECL-2.0
// POC console. Plain browser JavaScript, no dependencies. Every visible string comes
// from locales/<lang>.json.
'use strict';

const LINKS = {
  aspace_resource: 'http://localhost:8081/resources/1',
  aspace_public: 'http://localhost:8082/',
  dspace_ui: 'http://localhost:4000/',
  dspace_rest: 'http://localhost:8080/server/'
};

let T = {};

function fmt(template, values) {
  return String(template).replace(/\{(\w+)\}/g, (m, k) => (k in values ? String(values[k]) : m));
}

function el(tag, attrs, children) {
  const node = document.createElement(tag);
  Object.entries(attrs || {}).forEach(([k, v]) => {
    if (k === 'text') node.textContent = v;
    else node.setAttribute(k, v);
  });
  (children || []).forEach((c) => node.appendChild(c));
  return node;
}

function externalLink(key) {
  const sys = T.systems[key];
  return el('a', { href: LINKS[key], target: '_blank', rel: 'noopener noreferrer', class: 'link-arrow' }, [
    document.createTextNode(fmt(T.open, { name: sys.name }) + ' '),
    el('span', { class: 'visually-hidden', text: T.opens_new_tab })
  ]);
}

function renderStatic() {
  document.querySelectorAll('[data-i18n]').forEach((node) => {
    const value = T[node.getAttribute('data-i18n')];
    if (typeof value === 'string') node.textContent = value;
  });

  const journey = document.getElementById('journey');
  T.journey.forEach((step, i) => {
    journey.appendChild(el('li', { class: 'card step pkg-' + step.package.toLowerCase() }, [
      el('p', { class: 'eyebrow', text: fmt(T.step, { n: i + 1 }) + ' · ' + step.spec }),
      el('h3', { text: step.title }),
      el('p', { text: step.body }),
      externalLink(step.link)
    ]));
  });

  const systems = document.getElementById('systems');
  Object.keys(LINKS).forEach((key) => {
    systems.appendChild(el('li', { class: 'card system' }, [
      externalLink(key),
      el('p', { class: 'muted', text: T.systems[key].note }),
      el('p', { class: 'mono', text: LINKS[key] })
    ]));
  });
}

// ---------------------------------------------------------------- Package C button
const DSPACE_UI_PREFIX = 'http://localhost:4000/';

function renderPaper() {
  const dl = document.getElementById('try-c-paper');
  T.try_c_paper.forEach((f) => {
    dl.appendChild(el('dt', { text: f.label }));
    dl.appendChild(el('dd', { text: f.value }));
  });
}

function factList(rows) {
  const dl = el('dl', { class: 'facts' });
  rows.filter((r) => r[1]).forEach(([label, value]) => {
    dl.appendChild(el('dt', { text: label }));
    dl.appendChild(el('dd', { text: value }));
  });
  return dl;
}

function outputDetails(data) {
  if (!data.output) return null;
  return el('details', { class: 'output' }, [
    el('summary', { text: T.try_c_output }),
    el('pre', { class: 'mono', tabindex: '0', role: 'region', 'aria-label': T.try_c_output, text: data.output })
  ]);
}

function renderDeposit(data) {
  const box = document.getElementById('try-c-result');
  box.textContent = '';
  const ran = el('p', { class: 'muted small', text: fmt(T.try_c_ran, { time: data.ran_at, ms: data.ms }) });
  if (!data.ok) {
    const hint = (T.try_c_kinds || {})[data.kind];
    const parts = [
      el('h3', { text: T.try_c_error_heading }),
      el('p', { text: data.message || '' }),
      hint ? el('p', { text: hint }) : null,
      el('p', { class: 'muted small', text: fmt(T.try_c_kind, { kind: data.kind }) }),
      ran,
      outputDetails(data)
    ].filter(Boolean);
    box.appendChild(el('div', { class: 'deposit deposit-error' }, parts));
    return;
  }
  const s = data.stored || {};
  const parts = [el('h3', { text: T.try_c_ok_heading }), el('p', { text: data.message || '' })];
  if (s.ok) {
    const doi = (s.identifier || []).find((v) => v.indexOf('doi.org/') !== -1) || '';
    parts.push(el('h4', { text: T.try_c_stored }));
    parts.push(factList([
      [T.try_c_field_title, (s.title || []).join('; ')],
      [T.try_c_field_authors, (s.authors || []).join('; ')],
      [T.try_c_field_date, (s.date || []).join('; ')],
      [T.try_c_field_doi, doi],
      [T.try_c_field_type, (s.type || []).join('; ')],
      [T.try_c_field_handle, s.handle]
    ]));
  } else if (data.stored) {
    parts.push(el('p', { class: 'notice', text: fmt(T.try_c_readback_failed, { error: s.error || '' }) }));
  }
  if (typeof data.item === 'string' && data.item.indexOf(DSPACE_UI_PREFIX) === 0) {
    parts.push(el('p', {}, [el('a', { href: data.item, target: '_blank', rel: 'noopener noreferrer', class: 'link-arrow' }, [
      document.createTextNode(T.try_c_open_item + ' '),
      el('span', { class: 'visually-hidden', text: T.opens_new_tab })
    ])]));
    parts.push(el('p', { class: 'mono', text: data.item }));
  }
  parts.push(ran);
  const out = outputDetails(data);
  if (out) parts.push(out);
  box.appendChild(el('div', { class: 'deposit deposit-ok' }, parts));
}

async function sendPaper() {
  const button = document.getElementById('try-c-button');
  const status = document.getElementById('try-c-status');
  button.disabled = true;
  button.setAttribute('aria-busy', 'true');
  status.textContent = T.try_c_running;
  try {
    const res = await fetch('api/c/deposit', { method: 'POST', headers: { 'X-POC-Console': '1' }, cache: 'no-store' });
    if (res.status === 502 || res.status === 503 || res.status === 504) throw new Error('runner');
    const data = await res.json();
    renderDeposit(data);
    status.textContent = data.ok ? T.try_c_done : T.try_c_failed;
  } catch (e) {
    document.getElementById('try-c-result').textContent = '';
    status.textContent = T.try_c_runner_down;
  } finally {
    button.disabled = false;
    button.removeAttribute('aria-busy');
  }
}

function statusLabel(status) {
  return T['status_' + status] || status;
}

function renderResults(data) {
  const box = document.getElementById('results');
  box.textContent = '';
  const order = { A: 1, B: 2, C: 3 };
  const packages = (data.packages || []).slice().sort((a, b) => (order[a.package] || 9) - (order[b.package] || 9));
  if (!packages.length) {
    box.appendChild(el('p', { class: 'notice', text: T.results_none }));
    return;
  }
  packages.forEach((pkg) => {
    const passed = pkg.results.filter((r) => r.status === 'pass').length;
    const head = el('div', { class: 'result-head' }, [
      el('h3', { text: fmt(T.package_heading, pkg) }),
      el('p', { class: passed === pkg.results.length ? 'pill pill-ok' : 'pill pill-warn',
                text: fmt(T.summary, { passed, total: pkg.results.length }) })
    ]);
    const rows = pkg.results.map((r) => el('tr', {}, [
      el('th', { scope: 'row', class: 'mono', text: r.scenario }),
      el('td', {}, [el('span', { text: r.title }), el('span', { class: 'detail', text: r.detail || '' })]),
      el('td', {}, [el('span', { class: 'status status-' + r.status, text: statusLabel(r.status) })]),
      el('td', { class: 'num', text: r.ms == null ? '' : String(r.ms) })
    ]));
    const table = el('table', {}, [
      el('caption', { class: 'muted', text: fmt(T.ran_at, { time: pkg.ran_at, machine: pkg.machine }) }),
      el('thead', {}, [el('tr', {}, ['col_scenario', 'col_title', 'col_result', 'col_time']
        .map((k) => el('th', { scope: 'col', text: T[k] })))]),
      el('tbody', {}, rows)
    ]);
    box.appendChild(el('section', { class: 'card result' }, [head, el('div', { class: 'table-scroll', tabindex: '0', role: 'region', 'aria-label': fmt(T.package_heading, pkg) }, [table])]));
  });
}

async function start() {
  const lang = (document.documentElement.lang || 'en').split('-')[0];
  T = await (await fetch('locales/' + lang + '.json')).json();
  renderStatic();
  renderPaper();
  document.getElementById('try-c-button').addEventListener('click', sendPaper);
  try {
    const res = await fetch('assets/scorecard.json', { cache: 'no-store' });
    if (res.status === 404) return renderResults({ packages: [] });
    if (!res.ok) throw new Error(String(res.status));
    renderResults(await res.json());
  } catch (e) {
    document.getElementById('results').appendChild(el('p', { class: 'notice notice-error', text: T.results_error }));
  }
}

start();
