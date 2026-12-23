'use strict';

const assert = require('node:assert/strict');
const {mkdtempSync, readFileSync, rmSync, writeFileSync} = require('node:fs');
const {tmpdir} = require('node:os');
const path = require('node:path');
const {after, before, test} = require('node:test');
const {openLog, phoneLink, server} = require('./manta_demo_server.cjs');

let origin;
before(async () => {
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  origin = `http://127.0.0.1:${server.address().port}`;
});
after(() => {
  server.close();
  server.closeAllConnections();
});

const post = (body, headers = {}) => fetch(`${origin}/api/event`, {method: 'POST', body, headers});

test('passes a decision to the page, live and after a reload', async () => {
  const read = async stream => new TextDecoder().decode((await stream.read()).value);
  const live = (await fetch(`${origin}/api/stream`)).body.getReader();
  assert.match(await read(live), /event: start/);
  assert.equal((await post('{"kind":"decided","source":"카카오톡","situation":"ON_BODY"}')).status, 204);
  assert.match(await read(live), /event: manta\ndata: .*카카오톡/);
  assert.equal((await post('{"kind":"sound","source":"","rang":false}')).status, 204);
  assert.equal((await post('{"kind":"reaction","source":"","seconds":1.7}')).status, 204);
  assert.match(await read(live), /"rang":false/);
  const reloaded = (await fetch(`${origin}/api/stream`)).body.getReader();
  assert.match(await read(reloaded), /event: start\ndata: .*카카오톡/);
});

test('saves the CNN answers and brings them back from the file', async () => {
  const folder = mkdtempSync(path.join(tmpdir(), 'manta-demo-'));
  const file = path.join(folder, 'log', 'events.jsonl');
  try {
    openLog(file);
    await post('{"kind":"sensing","source":"새 앱"}');
    await post('{"kind":"judging","source":"","held":0.25}');
    const saved = readFileSync(file, 'utf8').trim().split('\n').map(line => JSON.parse(line));
    assert.deepEqual(saved.map(({kind}) => kind), ['sensing', 'judging']);
    assert.equal(saved[1].held, 0.25);

    writeFileSync(file, '{"kind":"decided","source":"옛 앱"}\n{"kind":"judging","source":"","held":0.75}\n{"cut');
    openLog(file);
    await post('{"kind":"hello","source":"P1"}');
    assert.equal(JSON.parse(readFileSync(file, 'utf8').trim().split('\n').at(-1)).kind, 'hello');
    const reader = (await fetch(`${origin}/api/stream`)).body.getReader();
    assert.match(new TextDecoder().decode((await reader.read()).value), /옛 앱.*"held":0\.75/);
  } finally {
    rmSync(folder, {recursive: true, force: true});
  }
});

test('repeats adb reverse and speaks only when the phone comes or goes', () => {
  const answers = [{stderr: 'adb.exe: no devices/emulators found\n'}, {stderr: 'still none'}, {}, {}, {stderr: 'gone'}];
  const commands = [];
  const said = [];
  const link = phoneLink(8770, (adb, args, options, answer) => {
    commands.push(args.join(' '));
    const {stderr = ''} = answers.shift();
    answer(stderr ? new Error('failed') : null, '', stderr);
  }, line => said.push(line));
  for (let i = 0; i < 5; i++) link();
  assert.deepEqual(new Set(commands), new Set(['reverse tcp:8770 tcp:8770']));
  assert.deepEqual(said, ['No phone over USB: adb.exe: no devices/emulators found',
    'Phone linked over USB. Enter 127.0.0.1:8770 in the app.', 'No phone over USB: gone']);
});

test('refuses bad events and events from web pages', async () => {
  assert.equal((await post('not json')).status, 400);
  assert.equal((await post('null')).status, 400);
  assert.equal((await post('{"kind":"other","source":"x"}')).status, 400);
  assert.equal((await post('x'.repeat(20_000))).status, 413);
  assert.equal((await post('{"kind":"hello","source":"x"}', {Origin: 'http://example.com'})).status, 403);
});
