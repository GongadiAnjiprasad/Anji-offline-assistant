const test = require('node:test');
const assert = require('node:assert/strict');
const qa = require('../qa/app.js');

test('initial QA state keeps every device check pending', () => {
  const state = qa.createInitialState();
  const summary = qa.summarize(state.results);
  assert.equal(summary.total, qa.TESTS.length);
  assert.equal(summary.pending, qa.TESTS.length);
  assert.equal(summary.completed, 0);
  assert.equal(summary.passRate, null);
  assert.ok(qa.TESTS.every((item) => state.results[item.id].status === 'pending'));
});

test('summary distinguishes pass, fail, skip and pending', () => {
  const state = qa.createInitialState();
  state.results[qa.TESTS[0].id].status = 'pass';
  state.results[qa.TESTS[1].id].status = 'fail';
  state.results[qa.TESTS[2].id].status = 'skip';
  const summary = qa.summarize(state.results);
  assert.equal(summary.pass, 1);
  assert.equal(summary.fail, 1);
  assert.equal(summary.skip, 1);
  assert.equal(summary.pending, qa.TESTS.length - 3);
  assert.equal(summary.completed, 3);
  assert.equal(summary.passRate, 50);
});

test('import normalization ignores unknown tests and invalid statuses', () => {
  const state = qa.createInitialState();
  state.results[qa.TESTS[0].id] = { status: 'not-a-status', note: 42 };
  state.results.unknown_test = { status: 'pass', note: 'ignore me' };
  const normalized = qa.normalizeState(state);
  assert.equal(normalized.results[qa.TESTS[0].id].status, 'pending');
  assert.equal(normalized.results[qa.TESTS[0].id].note, '');
  assert.equal(normalized.results.unknown_test, undefined);
});

test('report includes device context and manual notes without executing tests', () => {
  const state = qa.createInitialState();
  state.device.model = 'Test phone';
  state.device.android = 'Android test';
  state.results[qa.TESTS[0].id] = { status: 'pass', note: 'Observed on device' };
  const report = qa.createReport(state);
  assert.equal(report.application, 'Mitra QA Console');
  assert.equal(report.device.model, 'Test phone');
  assert.equal(report.tests.length, qa.TESTS.length);
  assert.equal(report.tests[0].note, 'Observed on device');
  assert.equal(report.summary.pass, 1);
});
