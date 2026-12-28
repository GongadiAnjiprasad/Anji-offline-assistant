(() => {
  'use strict';

  const STORAGE_KEY = 'mitra-qa-console-v1';
  const STATUSES = ['pending', 'pass', 'fail', 'skip'];
  const STATUS_LABELS = { pending: 'Pending', pass: 'Passed', fail: 'Failed', skip: 'Skipped' };
  const GROUPS = [
    { id: 'install', title: 'Installation & permissions' },
    { id: 'offline', title: 'Offline speech & local AI' },
    { id: 'local', title: 'Local assistant features' },
    { id: 'online', title: 'Opt-in online QA' },
    { id: 'release', title: 'Release & update safety' }
  ];
  const TESTS = [
    { id: 'install-launch', group: 'install', title: 'Install and cold launch', instruction: 'Install the selected APK and open Mitra from the launcher.', expected: 'The app opens without a crash and shows the voice-first home or guided setup.' },
    { id: 'microphone-permission', group: 'install', title: 'Microphone permission', instruction: 'Start a voice action and respond to Android’s runtime permission prompt.', expected: 'The prompt is visible; denying it leaves typed chat available.' },
    { id: 'notification-permission', group: 'install', title: 'Notification permission', instruction: 'On Android 13+, open the reminder/notification setup flow.', expected: 'Android’s permission screen opens and Mitra explains the consequence of denial.' },
    { id: 'offline-network-isolation', group: 'install', title: 'Offline network isolation', instruction: 'Enable airplane mode and use offline chat, ASR and TTS.', expected: 'Offline features continue without a provider request or runtime model download.' },
    { id: 'wake-word', group: 'offline', title: 'Wake word: Hey Mitra', instruction: 'Start hands-free listening and say “Hey Mitra” in a quiet room.', expected: 'The foreground microphone session starts and the phrase is detected reliably.' },
    { id: 'telugu-asr', group: 'offline', title: 'Telugu ASR', instruction: 'Speak a Telugu command or sentence through the hands-free flow.', expected: 'Telugu speech is recognized and routed to the correct local command/response.' },
    { id: 'english-asr', group: 'offline', title: 'English ASR', instruction: 'Speak an English command through the same flow.', expected: 'English speech is recognized and the expected local action or reply occurs.' },
    { id: 'telugu-tts', group: 'offline', title: 'Telugu TTS', instruction: 'Request a Telugu spoken reply using the bundled voice.', expected: 'Speech plays locally with intelligible Telugu pronunciation and no network fallback.' },
    { id: 'english-tts', group: 'offline', title: 'English TTS', instruction: 'Request an English spoken reply using the bundled Piper voice.', expected: 'Speech plays locally and the selected English voice is audible.' },
    { id: 'local-ai', group: 'offline', title: 'Bundled local AI reply', instruction: 'Ask an open-ended question while offline.', expected: 'The bundled local model produces a reply without a cloud fallback.' },
    { id: 'call-pause', group: 'offline', title: 'Cellular call pause/resume', instruction: 'Receive or make a cellular call during hands-free listening.', expected: 'Wake listening and speech pause during the call and resume afterward, subject to Android behavior.' },
    { id: 'text-chat', group: 'local', title: 'Text chat', instruction: 'Send a text message when microphone access is unavailable or denied.', expected: 'Typed chat remains usable and the reply is stored locally.' },
    { id: 'memory-recall', group: 'local', title: 'Local memory recall', instruction: 'Save or create a conversation/note, then ask for it later.', expected: 'Relevant local memory is found; lexical recall works without optional embeddings.' },
    { id: 'reminder', group: 'local', title: 'One-time reminder', instruction: 'Create a reminder a few minutes in the future.', expected: 'The reminder is saved, visible, and delivered subject to notification/exact-alarm settings.' },
    { id: 'read-only-files', group: 'local', title: 'Read-only file access', instruction: 'Select a folder through SAF and list or search a supported text file.', expected: 'Only the selected folder is accessible; no broad storage permission or silent mutation occurs.' },
    { id: 'workflow-approval', group: 'local', title: 'Approval-gated workflow', instruction: 'Plan a supported multi-step workflow and review it before approval.', expected: 'Nothing executes before explicit approval; a failed prefix stops the workflow safely.' },
    { id: 'language-style', group: 'local', title: 'Language and reply style', instruction: 'Switch between Telugu, English and Tenglish using settings or a voice command.', expected: 'The saved language/style preference persists and is reflected in subsequent replies.' },
    { id: 'online-disclosure', group: 'online', title: 'Online disclosure', instruction: 'Open AI settings in the optional online QA build and review the disclosure.', expected: 'The provider, data-sharing implications and opt-in choice are visible before enabling.' },
    { id: 'online-opt-in', group: 'online', title: 'Explicit online opt-in', instruction: 'Enter a test provider configuration and choose Save & enable.', expected: 'Online mode is off until the user explicitly saves and enables it; the key is stored locally encrypted.' },
    { id: 'online-fallback', group: 'online', title: 'Provider failure fallback', instruction: 'Use an invalid/unreachable test endpoint while online mode is enabled.', expected: 'No failed online text is shown; the installed local model is tried without a paid fallback.' },
    { id: 'online-clear-settings', group: 'online', title: 'Disable and clear settings', instruction: 'Use Disable & clear saved online settings after testing.', expected: 'Online replies stop, the active reply is cancelled where possible, and saved endpoint/model/key are removed.' },
    { id: 'offline-apk-permissions', group: 'release', title: 'Offline APK permission audit', instruction: 'Inspect the final release and sideload APKs, not only source manifests.', expected: 'Offline APKs have no INTERNET permission; only the explicit online QA build has it.' },
    { id: 'signature-update', group: 'release', title: 'Signature-safe update', instruction: 'Test an update with the same package and certificate, then review the different-signature case.', expected: 'Same identity updates in place; a different signature requires backup and careful uninstall handling.' },
    { id: 'sideload-reduced', group: 'release', title: 'Reduced sideload variant', instruction: 'Install the reduced sideload APK and inspect its features/manifest.', expected: 'Package is com.anji.offlineassistant.sideload and notification-listener access is absent.' },
    { id: 'play-protect', group: 'release', title: 'Play Protect / unknown sources', instruction: 'Review Android’s installation warning without bypassing a harmful-package block.', expected: 'The warning is understood and recorded; no security prompt is suppressed.' }
  ];

  function createInitialState() {
    const results = {};
    TESTS.forEach((test) => { results[test.id] = { status: 'pending', note: '' }; });
    return {
      version: 1,
      device: { model: '', android: '', apk: 'release' },
      results,
      updatedAt: null
    };
  }

  function normalizeState(input) {
    const initial = createInitialState();
    if (!input || typeof input !== 'object' || Array.isArray(input)) return initial;
    const sourceDevice = input.device && typeof input.device === 'object' && !Array.isArray(input.device) ? input.device : {};
    const sourceResults = input.results && typeof input.results === 'object' && !Array.isArray(input.results) ? input.results : {};
    const apkValues = ['release', 'sideload', 'online', 'other'];
    const device = {
      model: typeof sourceDevice.model === 'string' ? sourceDevice.model.slice(0, 200) : '',
      android: typeof sourceDevice.android === 'string' ? sourceDevice.android.slice(0, 100) : '',
      apk: apkValues.includes(sourceDevice.apk) ? sourceDevice.apk : 'release'
    };
    const results = {};
    TESTS.forEach((test) => {
      const candidate = sourceResults[test.id];
      results[test.id] = candidate && typeof candidate === 'object' && !Array.isArray(candidate) ? {
        status: STATUSES.includes(candidate.status) ? candidate.status : 'pending',
        note: typeof candidate.note === 'string' ? candidate.note.slice(0, 5000) : ''
      } : initial.results[test.id];
    });
    return {
      version: 1,
      device,
      results,
      updatedAt: typeof input.updatedAt === 'string' ? input.updatedAt : null
    };
  }

  function summarize(results) {
    const source = results && results.results ? results.results : results;
    const counts = { pending: 0, pass: 0, fail: 0, skip: 0 };
    TESTS.forEach((test) => {
      const status = source && source[test.id] ? source[test.id].status : 'pending';
      counts[STATUSES.includes(status) ? status : 'pending'] += 1;
    });
    const completed = counts.pass + counts.fail + counts.skip;
    const judged = counts.pass + counts.fail;
    return {
      total: TESTS.length,
      ...counts,
      completed,
      progress: TESTS.length ? Math.round((completed / TESTS.length) * 100) : 0,
      passRate: judged ? Math.round((counts.pass / judged) * 100) : null
    };
  }

  function createReport(state) {
    const normalized = normalizeState(state);
    return {
      application: 'Mitra QA Console',
      schemaVersion: 1,
      exportedAt: new Date().toISOString(),
      device: normalized.device,
      summary: summarize(normalized.results),
      tests: TESTS.map((test) => ({
        id: test.id,
        group: test.group,
        title: test.title,
        status: normalized.results[test.id].status,
        note: normalized.results[test.id].note
      }))
    };
  }

  const api = { STORAGE_KEY, STATUSES, STATUS_LABELS, GROUPS, TESTS, createInitialState, normalizeState, summarize, createReport };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (typeof document === 'undefined') return;

  const byId = (id) => document.getElementById(id);
  const make = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  };
  const filters = { query: '', group: 'all', status: 'all' };
  let state = createInitialState();
  let toastTimer = null;

  function showToast(message, isError = false) {
    const toast = byId('toast');
    if (!toast) return;
    toast.textContent = message;
    toast.classList.toggle('error', isError);
    toast.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { toast.hidden = true; }, 4200);
  }

  function loadState() {
    try {
      const raw = window.localStorage.getItem(STORAGE_KEY);
      return raw ? normalizeState(JSON.parse(raw)) : createInitialState();
    } catch (_) {
      return createInitialState();
    }
  }

  function formatDate(value) {
    if (!value) return 'Not started yet';
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? 'Saved in this browser' : `Last saved ${date.toLocaleString()}`;
  }

  function renderMeta() {
    byId('last-updated').textContent = formatDate(state.updatedAt);
  }

  function persist() {
    state.updatedAt = new Date().toISOString();
    try {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch (_) {
      showToast('Browser storage is unavailable; export the report to keep your results.', true);
    }
    renderMeta();
  }

  function renderSummary() {
    const summary = summarize(state.results);
    byId('summary-total').textContent = summary.total;
    byId('summary-pass').textContent = summary.pass;
    byId('summary-fail').textContent = summary.fail;
    byId('summary-pending').textContent = summary.pending;
    byId('progress-bar').style.width = `${summary.progress}%`;
    byId('progress-label').textContent = `${summary.completed} of ${summary.total} reviewed`;
    byId('pass-rate').textContent = summary.passRate === null ? 'No judged results yet' : `${summary.passRate}% pass rate among pass/fail checks`;
    renderMeta();
  }

  function renderDevice() {
    byId('device-model').value = state.device.model;
    byId('device-android').value = state.device.android;
    byId('device-apk').value = state.device.apk;
  }

  function matchesFilters(test) {
    const result = state.results[test.id];
    if (filters.group !== 'all' && test.group !== filters.group) return false;
    if (filters.status !== 'all' && result.status !== filters.status) return false;
    if (!filters.query) return true;
    const haystack = `${test.title} ${test.instruction} ${test.expected} ${result.note}`.toLowerCase();
    return haystack.includes(filters.query);
  }

  function updateCard(card, result) {
    card.dataset.status = result.status;
    const badge = card.querySelector('[data-status-badge]');
    if (badge) badge.textContent = STATUS_LABELS[result.status];
    const select = card.querySelector('select');
    if (select) select.value = result.status;
  }

  function createTestCard(test, index) {
    const result = state.results[test.id];
    const card = make('article', 'test-card');
    card.dataset.testId = test.id;
    card.dataset.status = result.status;
    card.setAttribute('data-testid', 'test-card');

    const top = make('div', 'test-card-top');
    const titleWrap = make('div', 'test-title-wrap');
    const titleCopy = make('div');
    titleCopy.append(
      make('h4', '', test.title),
      make('p', 'test-instruction', test.instruction)
    );
    titleWrap.append(make('span', 'test-number', String(index + 1).padStart(2, '0')), titleCopy);
    const badge = make('span', 'status-badge', STATUS_LABELS[result.status]);
    badge.dataset.statusBadge = 'true';
    top.append(titleWrap, badge);

    const expected = make('p', 'test-expected');
    expected.append(make('strong', '', 'Expected: '), document.createTextNode(test.expected));

    const controls = make('div', 'test-controls');
    const statusLabel = make('label', '', 'Status');
    const select = make('select');
    select.setAttribute('aria-label', `Status for ${test.title}`);
    STATUSES.forEach((status) => {
      const option = make('option', '', STATUS_LABELS[status]);
      option.value = status;
      option.selected = status === result.status;
      select.append(option);
    });
    statusLabel.append(select);

    const noteLabel = make('label', '', 'Notes / actual result');
    const textarea = make('textarea');
    textarea.rows = 2;
    textarea.maxLength = 5000;
    textarea.placeholder = 'What happened? Include the exact error text…';
    textarea.value = result.note;
    noteLabel.append(textarea);
    controls.append(statusLabel, noteLabel);

    select.addEventListener('change', () => {
      state.results[test.id].status = select.value;
      updateCard(card, state.results[test.id]);
      persist();
      renderSummary();
      if (filters.status !== 'all') renderTests();
    });
    textarea.addEventListener('input', () => {
      state.results[test.id].note = textarea.value;
      persist();
    });

    card.append(top, expected, controls);
    return card;
  }

  function renderTests() {
    const container = byId('test-groups');
    container.replaceChildren();
    let visibleCount = 0;
    GROUPS.forEach((group) => {
      const groupTests = TESTS.filter((test) => test.group === group.id && matchesFilters(test));
      if (!groupTests.length) return;
      visibleCount += groupTests.length;
      const section = make('section', 'test-group');
      section.id = `group-${group.id}`;
      const heading = make('div', 'test-group-heading');
      heading.append(
        make('span', 'group-marker'),
        make('h3', '', group.title),
        make('span', '', `${groupTests.length} ${groupTests.length === 1 ? 'check' : 'checks'}`)
      );
      const list = make('div', 'test-list');
      groupTests.forEach((test) => list.append(createTestCard(test, TESTS.indexOf(test))));
      section.append(heading, list);
      container.append(section);
    });
    byId('empty-state').hidden = visibleCount !== 0;
    byId('results-count').textContent = `${visibleCount} of ${TESTS.length} checks`;
  }

  function renderAll() {
    renderDevice();
    renderSummary();
    renderTests();
  }

  function exportReport() {
    const report = createReport(state);
    const blob = new Blob([JSON.stringify(report, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    const stamp = new Date().toISOString().replace(/[:.]/g, '-');
    link.href = url;
    link.download = `mitra-qa-report-${stamp}.json`;
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    showToast('JSON report exported. It contains only your entered device details and notes.');
  }

  async function importReport(event) {
    const file = event.target.files && event.target.files[0];
    if (!file) return;
    try {
      const parsed = JSON.parse(await file.text());
      state = normalizeState(parsed);
      persist();
      renderAll();
      showToast('Report imported and saved in this browser.');
    } catch (_) {
      showToast('Could not import that file. Choose a valid Mitra JSON report.', true);
    } finally {
      event.target.value = '';
    }
  }

  function resetReport() {
    if (!window.confirm('Reset all manual results and device details? This cannot be undone unless you exported a report.')) return;
    state = createInitialState();
    persist();
    renderAll();
    showToast('Manual results reset. CI evidence and APK links were not changed.');
  }

  async function copyText(text) {
    try {
      if (navigator.clipboard && window.isSecureContext) {
        await navigator.clipboard.writeText(text);
      } else {
        const temporary = make('textarea');
        temporary.value = text;
        temporary.style.position = 'fixed';
        temporary.style.opacity = '0';
        document.body.append(temporary);
        temporary.select();
        document.execCommand('copy');
        temporary.remove();
      }
      showToast('Command copied.');
    } catch (_) {
      showToast('Could not copy automatically. Select the command text instead.', true);
    }
  }

  function handleDeviceInput(event) {
    const key = event.target.dataset.device;
    if (!key || !Object.prototype.hasOwnProperty.call(state.device, key)) return;
    state.device[key] = event.target.value;
    persist();
  }

  function init() {
    state = loadState();
    GROUPS.forEach((group) => {
      const option = make('option', '', group.title);
      option.value = group.id;
      byId('group-filter').append(option);
    });
    renderAll();

    byId('device-form').addEventListener('input', handleDeviceInput);
    byId('device-form').addEventListener('change', handleDeviceInput);
    byId('test-search').addEventListener('input', (event) => { filters.query = event.target.value.trim().toLowerCase(); renderTests(); });
    byId('group-filter').addEventListener('change', (event) => { filters.group = event.target.value; renderTests(); });
    byId('status-filter').addEventListener('change', (event) => { filters.status = event.target.value; renderTests(); });
    byId('export-report').addEventListener('click', exportReport);
    byId('import-report').addEventListener('change', importReport);
    byId('print-report').addEventListener('click', () => window.print());
    byId('reset-report').addEventListener('click', resetReport);
    document.querySelectorAll('[data-copy]').forEach((button) => {
      button.addEventListener('click', () => copyText(button.dataset.copy));
    });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
