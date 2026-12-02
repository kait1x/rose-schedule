import test from 'node:test';
import assert from 'node:assert/strict';
import {
  STORAGE_KEY, initialState, normalizeState, readState, saveState, chooseDuration, remainingTime,
  startTimer, settleTimer, pauseTimer, resumeTimer, stopTimer, checkIn, localDay, petStage,
} from './pet-state.mjs';

function memoryStorage() {
  const values = new Map();
  return {
    getItem: (key) => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
  };
}

test('timer persists a deadline and awards exactly once after idle or reload', () => {
  const storage = memoryStorage();
  const started = startTimer(chooseDuration(initialState(), 10), 1234);
  assert.equal(remainingTime(started, 2234), 599_000);
  assert.equal(started.timer.endsAt, 601234);
  assert.equal(saveState(storage, started), true);
  const resumed = readState(storage).state;
  assert.equal(settleTimer(resumed, 601233).finished, false);
  const outcome = settleTimer(resumed, 791234);
  assert.deepEqual(outcome, {
    state: { leaves: 2, completed: 1, duration: 10, checkInDay: '', timer: null },
    finished: true,
  });
  assert.equal(saveState(storage, outcome.state), true);
  assert.deepEqual(settleTimer(readState(storage).state, 999999), { state: outcome.state, finished: false });
});

test('paused timer holds remaining time across reload and cannot be reselected', () => {
  const storage = memoryStorage();
  const paused = pauseTimer(startTimer(initialState(), 1000), 91_000);
  assert.equal(remainingTime(paused, 1_000_000), 810_000);
  assert.equal(chooseDuration(paused, 10), paused);
  assert.equal(startTimer(paused, 200_000), paused);
  assert.equal(settleTimer(paused, 1_000_000).finished, false);
  saveState(storage, paused);
  const resumed = resumeTimer(readState(storage).state, 500_000);
  assert.equal(resumed.timer.endsAt, 1_310_000);
  assert.equal(settleTimer(resumed, 1_309_999).finished, false);
  assert.equal(settleTimer(resumed, 1_310_000).state.completed, 1);
});

test('stopping an unfinished session does not remove previously earned leaves', () => {
  const previous = checkIn(initialState(), '2026-12-02');
  const current = startTimer(previous, 1000);
  assert.deepEqual(stopTimer(current, 2000), previous);
  assert.equal(stopTimer(current, 901_000).leaves, 3);
  assert.equal(pauseTimer(current, 901_000).timer, null);
});

test('calendar check-in is once per local day and skipped days do not punish', () => {
  const current = checkIn(initialState(), localDay(new Date(2026, 11, 2, 23, 55)));
  assert.equal(current.checkInDay, '2026-12-02');
  assert.equal(checkIn(current, '2026-12-02'), current);
  assert.equal(checkIn(current, '2026-12-01'), current);
  assert.equal(checkIn(current, 'not a date'), current);
  const later = checkIn(current, '2026-12-07');
  assert.equal(later.leaves, 2);
});

test('storage read and write failures keep an in-memory successful session possible', () => {
  const blocked = {
    getItem() { throw new Error('Access denied'); },
    setItem() { throw new Error('Disk unavailable'); },
  };
  assert.deepEqual(readState(blocked), { state: initialState(), available: false });
  assert.deepEqual(readState(null), { state: initialState(), available: false });
  const result = settleTimer(startTimer(readState(blocked).state, 10), 1_000_000);
  assert.equal(result.state.leaves, 2);
  assert.equal(saveState(blocked, result.state), false);
});

test('corrupt persisted data falls back without crediting or accepting invalid timers', () => {
  const storage = memoryStorage();
  storage.setItem(STORAGE_KEY, '{bad');
  assert.deepEqual(readState(storage), { state: initialState(), available: true });
  assert.deepEqual(normalizeState({ leaves: -5, completed: null, duration: 12, checkInDay: 'x',
    timer: { mode: 'paused', minutes: 25, remainingMs: 99_999_999 } }), initialState());
  assert.equal(normalizeState({ timer: { mode: 'running', minutes: 7, endsAt: 1234 } }).timer, null);
});

test('distinct stages show growth before and after each milestone', () => {
  assert.equal(petStage(0).name, 'Бутон');
  assert.equal(petStage(2).next.at, 3);
  assert.equal(petStage(3).name, 'Росток');
  assert.equal(petStage(9).name, 'Цветок');
  assert.equal(petStage(20).name, 'Маленький сад');
  assert.equal(petStage(29).next, null);
});
