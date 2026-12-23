'use strict';

// Receives MANTA's decisions from the phone and shows them on a page that only this laptop can open.
const {execFile} = require('node:child_process');
const {appendFileSync, existsSync, mkdirSync, readFileSync} = require('node:fs');
const {readFile} = require('node:fs/promises');
const {createServer} = require('node:http');
const path = require('node:path');

const PORT = Number(process.env.MANTA_DEMO_PORT || 8770);
const MAX_BODY = 16 * 1024;
// The page redraws these. The log keeps everything.
const MAX_EVENTS = 50;
const KINDS = new Set(['hello', 'sensing', 'judging', 'decided', 'sound', 'reaction', 'burst', 'phone_default']);

const events = [];
let log = null;
const viewers = new Set();

/** Drops the oldest alert together with the CNN answers that led to it. */
function keep(event) {
  events.push(event);
  while (events.filter(({kind}) => kind !== 'judging').length > MAX_EVENTS) events.shift();
  while (events[0]?.kind === 'judging') events.shift();
}

/** Brings back the last alerts, then adds every new event to the file, one JSON object per line. */
function openLog(file) {
  mkdirSync(path.dirname(file), {recursive: true});
  const lines = existsSync(file) ? readFileSync(file, 'utf8').split('\n') : [];
  for (const line of lines) {
    try {
      if (line) keep(JSON.parse(line));
    } catch {
      console.error('Skipped a damaged line in the log.');
    }
  }
  // Ends a line that was cut off, so that the next event is not lost with it.
  if (lines.at(-1)) appendFileSync(file, '\n');
  log = file;
}

function send(res, code, body = '', type = 'text/plain; charset=utf-8') {
  res.writeHead(code, {'Content-Type': type});
  res.end(body);
}

const write = (res, name, data) => res.write(`event: ${name}\ndata: ${JSON.stringify(data)}\n\n`);

async function receive(req, res) {
  // The phone never sends an Origin. This keeps other web pages from posting.
  if (req.headers.origin) return send(res, 403, 'Forbidden');
  const chunks = [];
  let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > MAX_BODY) return send(res, 413, 'Too large');
    chunks.push(chunk);
  }
  let event;
  try {
    event = JSON.parse(Buffer.concat(chunks).toString('utf8'));
  } catch {
    return send(res, 400, 'Not JSON');
  }
  if (!KINDS.has(event?.kind) || typeof event.source !== 'string') return send(res, 400, 'Unknown event');
  event.at = Date.now();
  for (const viewer of viewers) write(viewer, 'manta', event);
  keep(event);
  try {
    if (log) appendFileSync(log, `${JSON.stringify(event)}\n`);
  } catch (error) {
    console.error(`Could not save an event: ${error.message}`);
  }
  if (event.kind !== 'judging') console.log(new Date(event.at).toLocaleTimeString(), event.kind, event.source, event.situation ?? '');
  return send(res, 204);
}

function isThisLaptop(req) {
  const loopback = ['127.0.0.1', '::1', '::ffff:127.0.0.1'].includes(req.socket.remoteAddress);
  // Checking Host stops a web page from reading this one through DNS rebinding.
  return loopback && /^(127\.0\.0\.1|localhost):\d+$/.test(req.headers.host ?? '');
}

const server = createServer(async (req, res) => {
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Cross-Origin-Resource-Policy', 'same-origin');
  try {
    if (req.method === 'POST' && req.url === '/api/event') return await receive(req, res);
    if (!isThisLaptop(req)) return send(res, 403, 'Forbidden');
    if (req.method !== 'GET') return send(res, 405, 'Method not allowed');
    if (req.url === '/') {
      return send(res, 200, await readFile(path.join(__dirname, 'manta_demo.html')), 'text/html; charset=utf-8');
    }
    if (req.url === '/api/stream') {
      res.writeHead(200, {'Content-Type': 'text/event-stream; charset=utf-8'});
      write(res, 'start', {events});
      viewers.add(res);
      return res.on('close', () => viewers.delete(res));
    }
    return send(res, 404, 'Not found');
  } catch (error) {
    console.error(error.message);
    if (res.headersSent) return res.destroy();
    return send(res, 500, 'Server error');
  }
});

// Android Studio installs adb here without adding it to PATH.
const SDK_ADB = path.join(process.env.LOCALAPPDATA ?? '', 'Android', 'Sdk', 'platform-tools', 'adb.exe');

/**
 * Returns a function that runs adb reverse once, then calls done. The phone forgets the reverse whenever the cable is
 * plugged in again, so it has to be repeated. Speaks only when the link comes or goes.
 */
function phoneLink(port, run = execFile, say = console.log) {
  let adb = 'adb';
  let linked = null;
  return function link(done = () => {}) {
    const forward = `tcp:${port}`;
    run(adb, ['reverse', forward, forward], {windowsHide: true, timeout: 10_000}, (error, _stdout, stderr) => {
      if (error?.code === 'ENOENT' && adb !== SDK_ADB && existsSync(SDK_ADB)) {
        adb = SDK_ADB;
        return link(done);
      }
      if (!error !== linked) {
        linked = !error;
        const why = error?.code === 'ENOENT' ? 'adb not found' : String(stderr || error?.message).trim().split('\n')[0];
        say(linked ? `Phone linked over USB. Enter 127.0.0.1:${port} in the app.` : `No phone over USB: ${why}`);
      }
      return done();
    });
  };
}

module.exports = {openLog, phoneLink, server};

if (require.main === module) {
  openLog(path.join(__dirname, 'log', 'events.jsonl'));
  server.on('error', error => {
    // The phone has this port saved, so do not move to another one.
    console.error(`Could not start the MANTA demo on port ${PORT}: ${error.message}`);
    process.exitCode = 1;
  });
  // Only this laptop can connect. The phone arrives here through adb reverse over USB.
  server.listen(PORT, '127.0.0.1', () => {
    const page = `http://127.0.0.1:${PORT}/`;
    console.log(`MANTA demo: ${page}`);
    const link = phoneLink(PORT);
    // Waits for each answer before asking again, so a stuck adb cannot pile up.
    (function repeat() {
      link(() => setTimeout(repeat, 3_000));
    })();
    if (process.argv.includes('--open') && process.platform === 'win32') {
      execFile('rundll32.exe', ['url.dll,FileProtocolHandler', page], {windowsHide: true}, error => {
        if (error) console.log(`Open ${page} in your browser.`);
      });
    }
  });
}
