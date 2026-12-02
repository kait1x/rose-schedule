import {
  STORAGE_KEY, readState, saveState, chooseDuration, remainingTime, settleTimer, startTimer,
  pauseTimer, resumeTimer, stopTimer, localDay, checkIn, petStage,
} from './pet-state.mjs';

const $ = (id) => document.getElementById(id);
const buttons = [...document.querySelectorAll('.duration')];
const primary = $('timer-primary');
const reset = $('timer-reset');
const daily = $('daily');
const habitat = $('habitat');

let storage;
try { storage = window.localStorage; } catch { storage = null; }
const loaded = readState(storage);
let state = loaded.state;
let persistent = loaded.available;
let celebration;

function storageNotice() {
  const warning = $('storage-warning');
  warning.hidden = persistent;
  if (!persistent) warning.textContent = 'Хранилище недоступно. Прогресс виден сейчас, но может не сохраниться после закрытия.';
}

function persist(nextState) {
  if (nextState === state) return;
  state = nextState;
  persistent = saveState(storage, state);
  storageNotice();
}

function catchUp(now = Date.now()) {
  const result = settleTimer(state, now);
  if (!result.finished) return;
  if (persistent) {
    const loadedAgain = readState(storage);
    if (loadedAgain.available) {
      // A second tab may already have saved the same completion.
      state = loadedAgain.state;
    }
  }
  const fresh = settleTimer(state, now);
  if (!fresh.finished) return;
  persist(fresh.state);
  announce('Фокус завершён. Роузи получил 2 листика!', true);
}

function announce(text, celebrate = false) {
  $('status').textContent = text;
  if (celebrate) {
    habitat.setAttribute('data-celebrate', '');
    clearTimeout(celebration);
    celebration = setTimeout(() => habitat.removeAttribute('data-celebrate'), 750);
  }
}

function leafForm(count) {
  const n = Math.abs(count) % 100;
  if (n >= 11 && n <= 14) return 'листиков';
  return n % 10 === 1 ? 'листик' : n % 10 >= 2 && n % 10 <= 4 ? 'листика' : 'листиков';
}

function render(now = Date.now()) {
  const active = state.timer?.mode;
  const seconds = Math.ceil(remainingTime(state, now) / 1000);
  const number = (value) => String(value).padStart(2, '0');
  const time = number(Math.floor(seconds / 60)) + ':' + number(seconds % 60);
  if ($('clock').textContent !== time) $('clock').textContent = time;
  $('timer-caption').textContent = active === 'running' ? 'Идёт фокус' : active === 'paused' ? 'Пауза' : 'Готов, когда ты готов';
  const action = active === 'running' ? 'Пауза' : active === 'paused' ? 'Продолжить' : 'Начать фокус';
  if (primary.dataset.action !== action) {
    primary.dataset.action = action;
    primary.firstChild.textContent = action + ' ';
  }
  primary.disabled = false;
  reset.hidden = !active;
  for (const button of buttons) {
    button.disabled = Boolean(active);
    button.setAttribute('aria-pressed', Number(button.dataset.minutes) === (state.timer?.minutes ?? state.duration) ? 'true' : 'false');
  }
  const checkedToday = Boolean(state.checkInDay && localDay(new Date(now)) <= state.checkInDay);
  daily.disabled = checkedToday;
  daily.firstChild.textContent = checkedToday ? 'Уже отмечено сегодня ' : 'Отметить учебный день ';
  $('leaves').textContent = state.leaves;
  $('leaves').parentElement.setAttribute('aria-label', 'Собрано: ' + state.leaves + ' ' + leafForm(state.leaves));
  const stage = petStage(state.leaves);
  habitat.dataset.stage = stage.index;
  $('stage-name').textContent = stage.name;
  $('stage-hint').textContent = stage.hint;
  const left = stage.next ? stage.next.at - state.leaves : 0;
  $('stage-next').textContent = stage.next ? 'До нового этапа: ' + left + ' ' + leafForm(left) : 'Все этапы открыты';
  $('finished-count').textContent = 'Завершено фокусов: ' + state.completed;
}

function tick() {
  const now = Date.now();
  catchUp(now);
  render(now);
}

for (const button of buttons) {
  button.addEventListener('click', () => {
    const now = Date.now();
    catchUp(now);
    persist(chooseDuration(state, Number(button.dataset.minutes)));
    render(now);
  });
}
primary.addEventListener('click', () => {
  const now = Date.now();
  const previous = state.timer;
  catchUp(now);
  if (previous && !state.timer) { render(now); return; }
  if (state.timer?.mode === 'running') {
    persist(pauseTimer(state, now));
    announce('Фокус на паузе. Продолжишь, когда будет удобно.');
  } else if (state.timer?.mode === 'paused') {
    persist(resumeTimer(state, now));
    announce('Продолжаем фокус.');
  } else {
    persist(startTimer(state, now));
    announce('Фокус начался. Можно закрыть страницу: время продолжит идти.');
  }
  render(now);
});
reset.addEventListener('click', () => {
  const now = Date.now();
  catchUp(now);
  if (state.timer) {
    persist(stopTimer(state, now));
    announce('Фокус остановлен. Все собранные листики остались.');
  }
  render(now);
});
daily.addEventListener('click', () => {
  const now = Date.now();
  catchUp(now);
  const next = checkIn(state, localDay(new Date(now)));
  if (next !== state) {
    persist(next);
    announce('Учебный день отмечен. Роузи получил листик!', true);
  }
  render(now);
});

window.addEventListener('storage', (event) => {
  if (event.key !== STORAGE_KEY && event.key !== null) return;
  const latest = readState(storage);
  if (latest.available && persistent) {
    state = latest.state;
    tick();
  }
});
document.addEventListener('visibilitychange', () => { if (!document.hidden) tick(); });
window.addEventListener('pageshow', tick);
storageNotice();
tick();
setInterval(tick, 500);
