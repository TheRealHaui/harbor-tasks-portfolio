// Analysis page: builds a QueryDefinition from the clicked-together UI, shows a live
// preview from /api/analysis/preview and handles saved queries + exports.
// No framework on purpose - one file, plain DOM.
(function () {
    'use strict';

    const csrfToken = document.querySelector('meta[name="_csrf"]').content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]').content;
    const root = document.querySelector('main.analysis');
    const base = document.querySelector('link[rel=stylesheet]').getAttribute('href').replace(/css\/app\.css.*$/, '');

    const DEFAULT = {
        mode: 'AGGREGATE',
        dimensions: ['CLIENT', 'PROJECT'],
        measures: ['HOURS'],
        columns: ['DATE', 'USER', 'CLIENT', 'PROJECT', 'TASK', 'START', 'END', 'HOURS', 'DESCRIPTION'],
        pivot: null,
        filters: {period: 'THIS_MONTH'},
        sort: [],
        limit: null
    };

    let meta = null;           // dimensions, measures, users, ... from the server
    let state = clone(DEFAULT);
    let current = null;        // currently loaded saved query {id, name, canEdit, ...}
    let lastResult = null;
    let timer = null;
    let requestNo = 0;

    // ------------------------------------------------------------------ helpers

    function clone(o) { return JSON.parse(JSON.stringify(o)); }
    function $(sel) { return document.querySelector(sel); }
    function el(tag, attrs, ...children) {
        const e = document.createElement(tag);
        Object.entries(attrs || {}).forEach(([k, v]) => {
            if (k === 'class') e.className = v;
            else if (k.startsWith('on')) e.addEventListener(k.substring(2), v);
            else if (v !== null && v !== undefined && v !== false) e.setAttribute(k, v === true ? '' : v);
        });
        children.flat().forEach(c => e.append(c instanceof Node ? c : document.createTextNode(c == null ? '' : String(c))));
        return e;
    }

    async function api(method, path, body) {
        const opts = {method, headers: {'Accept': 'application/json'}};
        opts.headers[csrfHeader] = csrfToken;
        if (body !== undefined) {
            opts.headers['Content-Type'] = 'application/json';
            opts.body = JSON.stringify(body);
        }
        const res = await fetch(base + 'api/analysis/' + path, opts);
        if (res.status === 401) {
            window.location = base + 'login';
            throw new Error('Session expired');
        }
        if (res.status === 204) return null;
        let data = null;
        try { data = await res.json(); } catch (e) { /* empty body */ }
        if (!res.ok) {
            const msg = data && data.errors ? data.errors : ['Request failed (' + res.status + ')'];
            const err = new Error(msg.join('; '));
            err.errors = msg;
            throw err;
        }
        return data;
    }

    function labelOf(list, key) {
        const x = list.find(i => i.key === key);
        return x ? x.label : key;
    }

    // ------------------------------------------------------------------ definition

    function definition() {
        const f = state.filters;
        const filters = {
            period: f.period || 'ALL_TIME',
            from: f.period === 'CUSTOM' ? (f.from || null) : null,
            to: f.period === 'CUSTOM' ? (f.to || null) : null,
            userIds: f.userIds || [],
            clientIds: f.clientIds || [],
            projectIds: f.projectIds || [],
            taskIds: f.taskIds || [],
            billable: f.billable === undefined ? null : f.billable,
            sources: f.sources || [],
            descriptionContains: f.descriptionContains || null,
            minHours: state.mode === 'AGGREGATE' && f.minHours !== undefined && f.minHours !== null && f.minHours !== '' ? Number(f.minHours) : null
        };
        const d = {mode: state.mode, filters: filters, sort: state.sort, limit: state.limit || null};
        if (state.mode === 'AGGREGATE') {
            d.dimensions = state.dimensions;
            d.measures = state.measures;
            d.pivot = state.pivot && state.dimensions.includes(state.pivot) ? state.pivot : null;
        } else {
            d.columns = state.columns;
        }
        return d;
    }

    function loadDefinition(def) {
        state = clone(DEFAULT);
        state.mode = def.mode || 'AGGREGATE';
        if (def.dimensions) state.dimensions = def.dimensions;
        if (def.measures) state.measures = def.measures;
        if (def.columns && def.columns.length) state.columns = def.columns;
        state.pivot = def.pivot || null;
        state.filters = Object.assign({}, def.filters || {});
        state.sort = def.sort || [];
        state.limit = def.limit || null;
        renderBuilder();
        changed();
    }

    // ------------------------------------------------------------------ builder UI

    function renderPicker(selectedEl, availableEl, all, selected, onChange) {
        selectedEl.replaceChildren();
        selected.forEach((key, i) => {
            selectedEl.append(el('li', {},
                el('span', {class: 'name'}, labelOf(all, key)),
                el('button', {type: 'button', title: 'move up', disabled: i === 0, onclick: () => {
                    [selected[i - 1], selected[i]] = [selected[i], selected[i - 1]]; onChange();
                }}, '↑'),
                el('button', {type: 'button', title: 'move down', disabled: i === selected.length - 1, onclick: () => {
                    [selected[i + 1], selected[i]] = [selected[i], selected[i + 1]]; onChange();
                }}, '↓'),
                el('button', {type: 'button', title: 'remove', onclick: () => {
                    selected.splice(i, 1); onChange();
                }}, '✕')));
        });
        if (!selected.length) selectedEl.append(el('li', {class: 'muted empty'}, 'nothing selected'));
        availableEl.replaceChildren();
        all.filter(x => !selected.includes(x.key)).forEach(x => {
            availableEl.append(el('button', {type: 'button', class: 'chip', onclick: () => {
                selected.push(x.key); onChange();
            }}, '+ ' + x.label));
        });
    }

    function renderDims() {
        renderPicker($('#dims-selected'), $('#dims-available'), meta.dimensions, state.dimensions, () => {
            // sorting by a removed field makes no sense anymore
            state.sort = state.sort.filter(s => state.dimensions.includes(s.field) || state.measures.includes(s.field));
            renderDims(); changed();
        });
        const pivot = $('#pivot');
        pivot.replaceChildren(el('option', {value: ''}, '– none –'));
        state.dimensions.forEach(k => pivot.append(el('option', {value: k, selected: state.pivot === k}, labelOf(meta.dimensions, k))));
        if (!state.dimensions.includes(state.pivot)) state.pivot = null;
    }

    function renderCols() {
        renderPicker($('#cols-selected'), $('#cols-available'), meta.columns, state.columns, () => {
            state.sort = state.sort.filter(s => state.columns.includes(s.field));
            renderCols(); changed();
        });
    }

    function renderMeasures() {
        const box = $('#measures');
        box.replaceChildren();
        meta.measures.forEach(m => {
            const cb = el('input', {type: 'checkbox', value: m.key, checked: state.measures.includes(m.key)});
            cb.addEventListener('change', () => {
                if (cb.checked) state.measures.push(m.key);
                else state.measures = state.measures.filter(x => x !== m.key);
                // keep the order of the metadata list
                state.measures = meta.measures.map(x => x.key).filter(k => state.measures.includes(k));
                state.sort = state.sort.filter(s => state.dimensions.includes(s.field) || state.measures.includes(s.field));
                changed();
            });
            box.append(el('label', {}, cb, ' ' + m.label));
        });
    }

    function renderFilterList(detailsId, items, key) {
        const details = document.getElementById(detailsId);
        const box = details.querySelector('.filterbox');
        const count = details.querySelector('.count');
        const selected = new Set(state.filters[key] || []);
        box.replaceChildren();
        const search = el('input', {type: 'search', placeholder: 'filter list…'});
        const list = el('div', {class: 'filterlist'});
        const clear = el('button', {type: 'button', class: 'link'}, 'clear');
        clear.addEventListener('click', () => { state.filters[key] = []; renderFilters(); changed(); });
        box.append(el('div', {class: 'row compact'}, search, clear), list);
        items.forEach(it => {
            const cb = el('input', {type: 'checkbox', value: it.id, checked: selected.has(it.id)});
            cb.addEventListener('change', () => {
                const ids = new Set(state.filters[key] || []);
                cb.checked ? ids.add(it.id) : ids.delete(it.id);
                state.filters[key] = Array.from(ids);
                renderFilters();
                changed();
            });
            list.append(el('label', {'data-text': it.label.toLowerCase()}, cb, ' ' + it.label));
        });
        search.addEventListener('input', () => {
            const q = search.value.toLowerCase();
            list.querySelectorAll('label').forEach(l => { l.hidden = q && !l.dataset.text.includes(q); });
        });
        count.textContent = selected.size ? '(' + selected.size + ')' : '';
    }

    function renderFilters() {
        const f = state.filters;
        renderFilterList('f-users', meta.users, 'userIds');
        renderFilterList('f-clients', meta.clients, 'clientIds');
        // narrow projects/tasks by what is selected above them
        const clientIds = f.clientIds || [];
        const projects = clientIds.length ? meta.projects.filter(p => clientIds.includes(p.clientId)) : meta.projects;
        renderFilterList('f-projects', projects, 'projectIds');
        const projectIds = (f.projectIds || []).length ? f.projectIds : projects.map(p => p.id);
        renderFilterList('f-tasks', meta.tasks.filter(t => projectIds.includes(t.projectId)), 'taskIds');
    }

    function renderBuilder() {
        document.querySelectorAll('input[name=mode]').forEach(r => { r.checked = r.value === state.mode; });
        document.querySelectorAll('[data-mode]').forEach(s => { s.hidden = s.dataset.mode !== state.mode; });
        renderDims();
        renderMeasures();
        renderCols();
        const f = state.filters;
        $('#period').value = f.period || 'ALL_TIME';
        $('#custom-range').hidden = f.period !== 'CUSTOM';
        $('#from').value = f.from || '';
        $('#to').value = f.to || '';
        $('#billable').value = f.billable === true ? 'true' : f.billable === false ? 'false' : '';
        document.querySelectorAll('#sources input').forEach(cb => { cb.checked = (f.sources || []).includes(cb.value); });
        $('#desc').value = f.descriptionContains || '';
        $('#minHours').value = f.minHours == null ? '' : f.minHours;
        $('#limit').value = state.limit || '';
        renderFilters();
    }

    function bindStaticInputs() {
        document.querySelectorAll('input[name=mode]').forEach(r => r.addEventListener('change', () => {
            state.mode = r.value;
            state.sort = [];
            renderBuilder();
            changed();
        }));
        $('#pivot').addEventListener('change', e => { state.pivot = e.target.value || null; changed(); });
        const period = $('#period');
        meta.periods.forEach(p => period.append(el('option', {value: p.key}, p.label)));
        period.addEventListener('change', () => {
            state.filters.period = period.value;
            $('#custom-range').hidden = period.value !== 'CUSTOM';
            changed();
        });
        $('#from').addEventListener('change', e => { state.filters.from = e.target.value || null; changed(); });
        $('#to').addEventListener('change', e => { state.filters.to = e.target.value || null; changed(); });
        $('#billable').addEventListener('change', e => {
            state.filters.billable = e.target.value === '' ? null : e.target.value === 'true';
            changed();
        });
        document.querySelectorAll('#sources input').forEach(cb => cb.addEventListener('change', () => {
            state.filters.sources = Array.from(document.querySelectorAll('#sources input:checked')).map(x => x.value);
            changed();
        }));
        $('#desc').addEventListener('input', e => { state.filters.descriptionContains = e.target.value; changed(); });
        $('#minHours').addEventListener('input', e => { state.filters.minHours = e.target.value === '' ? null : e.target.value; changed(); });
        $('#limit').addEventListener('input', e => { state.limit = e.target.value ? parseInt(e.target.value, 10) : null; changed(); });
        $('#reset').addEventListener('click', () => { current = null; showCurrent(); loadDefinition(DEFAULT); });

        document.querySelectorAll('button.export').forEach(b => b.addEventListener('click', () => exportAs(b.dataset.format)));
        $('#save').addEventListener('click', () => {
            if (current && current.canEdit) saveQuery(current.id, current.name, current.description, current.shared);
            else openSaveDialog();
        });
        $('#save-as').addEventListener('click', () => openSaveDialog(true));
        $('#save-cancel').addEventListener('click', () => { $('#save-dialog').hidden = true; });
        $('#save-confirm').addEventListener('click', () => {
            const asNew = $('#save-dialog').dataset.asNew === 'true';
            saveQuery(asNew ? null : (current && current.canEdit ? current.id : null),
                $('#save-name').value, $('#save-desc').value, $('#save-shared').checked);
        });
    }

    // ------------------------------------------------------------------ preview

    function changed() {
        clearTimeout(timer);
        timer = setTimeout(runPreview, 300);
    }

    async function runPreview() {
        const no = ++requestNo;
        const started = performance.now();
        $('#info').textContent = 'running…';
        try {
            const result = await api('POST', 'preview', definition());
            if (no !== requestNo) return; // a newer request is on its way
            $('#errors').hidden = true;
            lastResult = result;
            renderResult(result, Math.round(performance.now() - started));
        } catch (e) {
            if (no !== requestNo) return;
            showErrors(e.errors || [e.message]);
            $('#info').textContent = '';
        }
    }

    function showErrors(errors) {
        const box = $('#errors');
        box.replaceChildren(el('ul', {}, errors.map(x => el('li', {}, x))));
        box.hidden = false;
    }

    function formatValue(v, type) {
        if (v === null || v === undefined) return '';
        if (type === 'DECIMAL' && typeof v === 'number') return v.toFixed(2);
        return String(v);
    }

    function renderResult(r, ms) {
        const table = $('#result');
        table.replaceChildren();
        const sortable = !(state.mode === 'AGGREGATE' && state.pivot);
        const activeSort = state.sort[0];

        const headRow = el('tr');
        r.columns.forEach(c => {
            const isNum = c.type === 'INTEGER' || c.type === 'DECIMAL';
            let arrow = '';
            if (activeSort && activeSort.field === c.key) arrow = activeSort.dir === 'DESC' ? ' ▼' : ' ▲';
            const th = el('th', {class: (isNum ? 'num' : '') + (sortable ? ' sortable' : ''), title: sortable ? 'click to sort' : ''},
                c.label + arrow);
            if (sortable) {
                th.addEventListener('click', () => {
                    const dir = activeSort && activeSort.field === c.key && activeSort.dir === 'ASC' ? 'DESC'
                        : activeSort && activeSort.field === c.key && activeSort.dir === 'DESC' ? null : 'ASC';
                    state.sort = dir ? [{field: c.key, dir: dir}] : [];
                    changed();
                });
            }
            headRow.append(th);
        });
        table.append(el('thead', {}, headRow));

        // inline bars for the first numeric measure column (summary mode only)
        let barIdx = -1, max = 0;
        if (state.mode === 'AGGREGATE' && !state.pivot) {
            barIdx = r.columns.findIndex(c => c.type === 'DECIMAL' || c.type === 'INTEGER');
            if (barIdx >= 0) r.rows.forEach(row => { if (typeof row[barIdx] === 'number') max = Math.max(max, row[barIdx]); });
        }

        const body = el('tbody');
        r.rows.forEach(row => {
            const tr = el('tr');
            row.forEach((v, i) => {
                const c = r.columns[i];
                const isNum = c.type === 'INTEGER' || c.type === 'DECIMAL';
                const td = el('td', {class: isNum ? 'num' : ''}, formatValue(v, c.type));
                if (i === barIdx && max > 0 && typeof v === 'number') {
                    const pct = Math.round(100 * v / max);
                    td.style.background = 'linear-gradient(to left, var(--bar) ' + pct + '%, transparent ' + pct + '%)';
                }
                tr.append(td);
            });
            body.append(tr);
        });
        if (!r.rows.length) {
            body.append(el('tr', {}, el('td', {colspan: r.columns.length || 1, class: 'muted'}, 'No data for this selection.')));
        }
        table.append(body);

        if (r.totals) {
            const tr = el('tr');
            r.totals.forEach((v, i) => {
                const c = r.columns[i];
                const isNum = c.type === 'INTEGER' || c.type === 'DECIMAL';
                tr.append(el('td', {class: isNum ? 'num' : ''}, formatValue(v, typeof v === 'number' ? c.type : 'TEXT')));
            });
            table.append(el('tfoot', {}, tr));
        }

        const info = [r.rows.length + ' rows', ms + ' ms'];
        if (r.truncated) info.push('preview is cut off – exports contain more rows (up to the configured export limit)');
        const period = (r.description || []).find(x => x.startsWith('Period'));
        if (period) info.unshift(period);
        $('#info').textContent = info.join(' · ');
    }

    // ------------------------------------------------------------------ export

    function exportAs(format) {
        const form = $('#export-form');
        form.elements.definition.value = JSON.stringify(definition());
        form.elements.format.value = format;
        form.elements.title.value = $('#title').value;
        form.submit();
    }

    // ------------------------------------------------------------------ saved queries

    async function loadSavedList() {
        const box = $('#saved-list');
        try {
            const list = await api('GET', 'saved');
            box.replaceChildren();
            if (!list.length) {
                box.append(el('em', {class: 'muted'}, 'none yet – build a query and click Save'));
                return;
            }
            list.forEach(q => {
                const item = el('div', {class: 'saved' + (current && current.id === q.id ? ' active' : '')},
                    el('a', {href: '#', class: 'name', title: q.description || '', onclick: ev => { ev.preventDefault(); openSaved(q.id); }}, q.name),
                    q.shared ? el('span', {class: 'tag light'}, 'shared') : '',
                    q.mine ? '' : el('span', {class: 'muted small'}, ' by ' + q.owner),
                    el('span', {class: 'saved-actions'},
                        ['xlsx', 'csv', 'json', 'pdf'].map(fmt =>
                            el('a', {href: base + 'analysis/saved/' + q.id + '/export?format=' + fmt, title: 'run & download ' + fmt}, fmt)),
                        q.canEdit ? el('button', {type: 'button', class: 'link danger-text', title: 'delete', onclick: () => deleteSaved(q)}, '✕') : ''));
                box.append(item);
            });
        } catch (e) {
            box.replaceChildren(el('span', {class: 'error-text'}, e.message));
        }
    }

    async function openSaved(id) {
        try {
            const q = await api('GET', 'saved/' + id);
            current = q;
            $('#title').value = q.name;
            showCurrent();
            loadDefinition(q.definition);
            loadSavedList();
            history.replaceState(null, '', base + 'analysis?saved=' + id);
        } catch (e) {
            showErrors(e.errors || [e.message]);
        }
    }

    function showCurrent() {
        const box = $('#current-saved');
        if (!current) {
            box.textContent = '';
            $('#save').textContent = 'Save';
            return;
        }
        box.textContent = 'Saved query: ' + current.name + (current.canEdit ? '' : ' (read-only, owned by ' + current.owner + ')')
            + (current.description ? ' – ' + current.description : '');
        $('#save').textContent = current.canEdit ? 'Save changes' : 'Save';
    }

    function openSaveDialog(asNew) {
        const d = $('#save-dialog');
        d.dataset.asNew = asNew ? 'true' : 'false';
        $('#save-name').value = asNew && current ? current.name + ' (copy)' : ($('#title').value || '');
        $('#save-desc').value = current && !asNew ? (current.description || '') : '';
        $('#save-shared').checked = current && !asNew ? current.shared : false;
        d.hidden = false;
        $('#save-name').focus();
    }

    async function saveQuery(id, name, description, shared) {
        try {
            const saved = await api('POST', 'saved', {id: id, name: name, description: description, shared: shared, definition: definition()});
            current = saved;
            $('#title').value = saved.name;
            $('#save-dialog').hidden = true;
            $('#errors').hidden = true;
            showCurrent();
            loadSavedList();
            history.replaceState(null, '', base + 'analysis?saved=' + saved.id);
            flash('Saved "' + saved.name + '"');
        } catch (e) {
            showErrors(e.errors || [e.message]);
        }
    }

    async function deleteSaved(q) {
        if (!confirm('Delete saved query "' + q.name + '"?')) return;
        try {
            await api('DELETE', 'saved/' + q.id);
            if (current && current.id === q.id) {
                current = null;
                showCurrent();
                history.replaceState(null, '', base + 'analysis');
            }
            loadSavedList();
        } catch (e) {
            showErrors(e.errors || [e.message]);
        }
    }

    function flash(text) {
        const box = $('#current-saved');
        const note = el('span', {class: 'flash'}, ' ✓ ' + text);
        box.append(note);
        setTimeout(() => note.remove(), 2500);
    }

    // ------------------------------------------------------------------ start

    async function init() {
        try {
            meta = await api('GET', 'metadata');
        } catch (e) {
            showErrors(['Could not load metadata: ' + e.message]);
            return;
        }
        bindStaticInputs();
        renderBuilder();
        const savedId = root.dataset.savedId;
        if (savedId) {
            await openSaved(savedId);
        } else {
            changed();
        }
        loadSavedList();
    }

    init();
})();
