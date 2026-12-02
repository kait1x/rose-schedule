const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const test = require('node:test');

const variants = [
  ['Физмат', 'RoseSchedule-core.js', 'RoseSchedule-v2'],
  ['Соц-эко', 'soc-eco/RoseSchedule-core.js', 'RoseSchedule-social-v2'],
];

function scriptable(variant, settings = {}) {
  const [, core, directory] = variant;
  const settingsPath = '/documents/' + directory + '/settings.json';
  const homeworkPath = '/documents/' + directory + '/personal-homework.json';
  const donePath = '/documents/' + directory + '/homework-done.json';
  const files = new Map([[settingsPath, JSON.stringify(settings)]]);
  const shown = [], planned = [], opened = [], webviews = [];
  let input;
  let webResult;
  const fileManager = {
    joinPath: (p, q) => p + '/' + q,
    documentsDirectory: () => '/documents',
    fileExists: p => files.has(p),
    createDirectory: () => {},
    readString: p => files.get(p),
    writeString: (p, value) => files.set(p, value),
  };
  class Alert {
    actions = [];
    addAction(value) { this.actions.push(value); }
    addCancelAction() {}
    addTextField() {}
    textFieldValue() { return input; }
    presentSheet() { return this.presentAlert(); }
    async presentAlert() {
      shown.push({title: this.title, actions: this.actions});
      assert.ok(planned.length, 'Unexpected alert: ' + this.title + '\n' + this.message);
      return planned.shift();
    }
  }
  class WebView {
    async loadHTML(html) { webviews.push(html); }
    async present() {}
    async evaluateJavaScript(script) {
      assert.equal(script, 'window.exportHomework()');
      return webResult;
    }
  }
  const context = {
    module: {exports: {}}, Alert, WebView, console,
    config: {runsInWidget: false},
    FileManager: {local: () => fileManager},
    Safari: {open: url => opened.push(url)},
  };
  const file = path.join(__dirname, '..', core);
  vm.runInNewContext(fs.readFileSync(file, 'utf8'), context, {filename: file});
  return {
    shown, opened, webviews, files, settingsPath, homeworkPath, donePath,
    input: value => { input = value; },
    webResult: value => { webResult = value; },
    read: file => JSON.parse(files.get(file)),
    async run(choices) {
      planned.push(...choices);
      await context.module.exports.run();
      assert.equal(planned.length, 0, 'Unused actions');
    },
  };
}

for (const variant of variants) {
  const [name] = variant;
  test(name + ': opt-in setup saves only the page URL and opens it on tap', async () => {
    const s = scriptable(variant, {theme: 'Rose'});
    s.input(' https://school.example.org/homework/ ');
    await s.run([1, 1, 0, 1, -1]);
    assert.deepEqual(s.shown[1].actions, ['Личные задания', 'Подключить общую домашку']);
    assert.deepEqual(s.opened, ['https://school.example.org/homework/']);
    assert.equal(s.read(s.settingsPath).sharedHomeworkURL, 'https://school.example.org/homework/');
    assert.equal(s.read(s.settingsPath).theme, 'Rose');
  });

  test(name + ': blocks insecure or credential-bearing URLs', async () => {
    for (const bad of [
      'http://school.example.org',
      'https://name@school.example.org/',
      'https://school.example.org/?code=invite',
      'https://school.example.org/#invite',
      'https://school.example.org:65536/',
    ]) {
      const s = scriptable(variant);
      s.input(bad);
      await s.run([1, 1, 0, 0, -1, -1]);
      assert.equal(s.shown[3].title, 'Проверь ссылку');
      assert.deepEqual(s.opened, []);
      assert.equal(s.read(s.settingsPath).sharedHomeworkURL, undefined);
    }
  });

  test(name + ': clearing link leaves personal homework reachable and saved', async () => {
    const s = scriptable(variant, {sharedHomeworkURL: 'https://school.example.org/'});
    s.input('');
    s.files.set(s.homeworkPath, JSON.stringify({ '2020-01-01': { '0': 'Старое локальное ДЗ' } }));
    s.webResult({changes: {'2030-01-01': {'1': 'Новое локальное ДЗ'}}, done: { one: true }});
    await s.run([1, 2, 0, 0, -1]);
    assert.equal(s.read(s.settingsPath).sharedHomeworkURL, '');
    assert.equal(s.webviews.length, 1);
    assert.match(s.webviews[0], /window\.exportHomework/);
    assert.deepEqual(s.opened, []);
    assert.deepEqual(s.read(s.homeworkPath), {
      '2020-01-01': { '0': 'Старое локальное ДЗ' },
      '2030-01-01': { '1': 'Новое локальное ДЗ' },
    });
    assert.deepEqual(s.read(s.donePath), {one: true});
  });
}
