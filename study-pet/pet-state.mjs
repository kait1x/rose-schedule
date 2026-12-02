export const STORAGE_KEY = 'rose-study-pet:v1';
export const DURATIONS = Object.freeze([10, 15, 25]);
export const STAGES = Object.freeze([
  { at: 0, name: 'Бутон', hint: 'Тихонько осваивается и держит книжку вверх ногами.' },
  { at: 3, name: 'Росток', hint: 'Уже обжился и с удовольствием листает страницы.' },
  { at: 9, name: 'Цветок', hint: 'Расцвёл! Теперь в его книжке живут закладки.' },
  { at: 20, name: 'Маленький сад', hint: 'Тут уже целая библиотека для одного Роузи.' },
]);

const dayPattern = /^\d{4}-\d{2}-\d{2}$/;
const validCount = (value) => Number.isSafeInteger(value) && value >= 0;
const increase = (value, amount = 1) => Math.min(Number.MAX_SAFE_INTEGER, value + amount);
const safeNow = (value) => Number.isSafeInteger(value) && value >= 0;

export function initialState() {
  return { leaves: 0, completed: 0, duration: 15, checkInDay: '', timer: null };
}

export function normalizeState(raw) {
  const clean = initialState();
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return clean;
  if (validCount(raw.leaves)) clean.leaves = raw.leaves;
  if (validCount(raw.completed)) clean.completed = raw.completed;
  if (DURATIONS.includes(raw.duration)) clean.duration = raw.duration;
  if (typeof raw.checkInDay === 'string' && dayPattern.test(raw.checkInDay)) clean.checkInDay = raw.checkInDay;
  const timer = raw.timer;
  if (!timer || !DURATIONS.includes(timer.minutes)) return clean;
  const { minutes, endsAt, remainingMs } = timer;
  if (timer.mode === 'running' && safeNow(endsAt) && endsAt > 0) {
    clean.timer = { mode: 'running', minutes, endsAt };
  } else if (timer.mode === 'paused' && Number.isSafeInteger(remainingMs) && remainingMs > 0 && remainingMs <= minutes * 60_000) {
    clean.timer = { mode: 'paused', minutes, remainingMs };
  }
  return clean;
}

export function readState(storage) {
  try {
    const raw = storage.getItem(STORAGE_KEY);
    if (raw === null) return { state: initialState(), available: true };
    try {
      return { state: normalizeState(JSON.parse(raw)), available: true };
    } catch {
      return { state: initialState(), available: true };
    }
  } catch {
    return { state: initialState(), available: false };
  }
}

export function saveState(storage, state) {
  try {
    storage.setItem(STORAGE_KEY, JSON.stringify(state));
    return true;
  } catch {
    return false;
  }
}

export function remainingTime(state, now) {
  const timer = state.timer;
  if (!timer) return state.duration * 60_000;
  return timer.mode === 'paused' ? timer.remainingMs : Math.max(0, timer.endsAt - now);
}

export function settleTimer(state, now) {
  if (!safeNow(now) || state.timer?.mode !== 'running' || now < state.timer.endsAt) {
    return { state, finished: false };
  }
  return {
    state: { ...state, leaves: increase(state.leaves, 2), completed: increase(state.completed), timer: null },
    finished: true,
  };
}

export function chooseDuration(state, minutes) {
  return state.timer || !DURATIONS.includes(minutes) ? state : { ...state, duration: minutes };
}

export function startTimer(state, now) {
  if (state.timer || !safeNow(now) || !safeNow(now + state.duration * 60_000)) return state;
  return { ...state, timer: { mode: 'running', minutes: state.duration, endsAt: now + state.duration * 60_000 } };
}

export function pauseTimer(state, now) {
  const outcome = settleTimer(state, now).state;
  if (outcome.timer?.mode !== 'running' || !safeNow(now)) return outcome;
  const { minutes } = outcome.timer;
  const remainingMs = Math.min(minutes * 60_000, remainingTime(outcome, now));
  return { ...outcome, timer: { mode: 'paused', minutes, remainingMs } };
}

export function resumeTimer(state, now) {
  const timer = state.timer;
  if (timer?.mode !== 'paused' || !safeNow(now) || !safeNow(now + timer.remainingMs)) return state;
  return { ...state, timer: { mode: 'running', minutes: timer.minutes, endsAt: now + timer.remainingMs } };
}

export function stopTimer(state, now) {
  const current = settleTimer(state, now).state;
  return current.timer ? { ...current, timer: null } : current;
}

export function localDay(date = new Date()) {
  const year = String(date.getFullYear()).padStart(4, '0');
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return year + '-' + month + '-' + day;
}

export function checkIn(state, today) {
  if (typeof today !== 'string' || !dayPattern.test(today) || (state.checkInDay && today <= state.checkInDay)) return state;
  return { ...state, leaves: increase(state.leaves), checkInDay: today };
}

export function petStage(leaves) {
  let index = 0;
  while (index + 1 < STAGES.length && leaves >= STAGES[index + 1].at) index++;
  return { index, ...STAGES[index], next: STAGES[index + 1] ?? null };
}
