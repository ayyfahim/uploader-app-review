// Tests the endpoint on a pretend Cloudflare, with a pretend text company.  npm i miniflare@4 (anywhere), then: NODE_PATH=.../node_modules node cloud/test_endpoint.mjs
import { createRequire } from 'module'; import http from 'http'; import fs from 'fs'; import os from 'os'; import path from 'path'; import { execFile } from 'child_process'; import { fileURLToPath } from 'url'; import crypto from 'crypto';
const { Miniflare } = createRequire(import.meta.url)('miniflare'), here = path.dirname(fileURLToPath(import.meta.url)), tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ep-'));
let bad = 0; const is = (what, got, want) => { const ok = JSON.stringify(got) === JSON.stringify(want); if (!ok) bad++; console.log(ok ? '  ok   ' : '  WRONG', what, ok ? '' : `got ${JSON.stringify(got)} want ${JSON.stringify(want)}`); };
const texts = []; let smsAnswer = { error: 0, msg: 'ok' };
const sms = http.createServer((q, s) => { let b = ''; q.on('data', d => b += d); q.on('end', () => { texts.push(Object.fromEntries(new URLSearchParams(b))); s.end(JSON.stringify(smsAnswer)); }); }); await new Promise(r => sms.listen(0, '127.0.0.1', r));
const mf = new Miniflare({ modules: true, scriptPath: path.join(here, 'endpoint-worker.js'), compatibilityDate: '2026-08-01', r2Buckets: ['BOX'], bindings: { SMS_KEY: 'topsecretsms', SMS_URL: `http://127.0.0.1:${sms.address().port}/` } });
const base = (await mf.ready).origin, box = await mf.getR2Bucket('BOX');
const run = (cmd, args, env = {}) => new Promise(r => execFile(cmd, args, { env: { ...process.env, no_proxy: '*', NO_PROXY: '*', ...env } }, (e, out, err) => r({ code: e ? e.code : 0, out: out + err })));
const users = {};
for (const [name, max] of [['ali', 8], ['bina', 10]]) {
  const d = path.join(tmp, name), r = await run('python3', [path.join(here, 'new_user.py'), '--name', name, '--address', 'https://x.test', '--out', d, '--client-id', 'ci', '--client-secret', 'cs', '--texts-per-day', String(max)]); if (r.code) throw Error(r.out);
  await box.put(`u/${name}.json`, fs.readFileSync(path.join(d, 'user.json'), 'utf8')); const app = JSON.parse(Buffer.from(fs.readFileSync(path.join(d, 'app-code.txt'), 'utf8').trim().slice(4), 'base64url'));
  await run('unzip', ['-q', path.join(d, 'youtube-uploader.zip'), '-d', d]); const kit = path.join(d, 'youtube-uploader'); fs.writeFileSync(path.join(kit, 'address.json'), JSON.stringify({ address: base }));
  users[name] = { send: fs.readFileSync(path.join(d, 'claude-key.txt'), 'utf8').trim(), app, kit, d };
  if (r.out.includes(users[name].send) || r.out.includes(app.triggerKey)) is('nothing secret shown', false, true);
}
const { ali, bina } = users, phone = (u, m, p, body, h = {}) => fetch(base + '/mail' + p, { method: m, body, headers: { Authorization: 'Bearer ' + u.app.mailboxKey, ...h } }), claude = (key, m, p, body) => fetch(base + '/send' + p, { method: m, body, headers: { 'X-Api-Key': key } });
const kit = (u, ...a) => run('python3', [path.join(u.kit, 'send.py'), ...a], { UPLOADER_KEY: u.send });
const good = (u, msg) => { const p = msg.split(' '), t = p.slice(0, 3).join(' '); return p[3] === crypto.createHmac('sha256', u.app.triggerKey).update(t).digest('hex').slice(0, 32); };
const opt = path.join(tmp, 'o.json'), vid = path.join(tmp, 'v.mp4'), O = { title: 'হ্যালো Hello', visibility: 'private', madeForKids: false, aiContent: true }; const options = o => fs.writeFileSync(opt, JSON.stringify(o)); options(O);
const video = crypto.randomBytes(3e6); fs.writeFileSync(vid, video);

console.log('keys'); is('no key', (await fetch(base + '/send')).status, 403); is('wrong key', (await claude('ali.' + '0'.repeat(64), 'GET', '')).status, 403); is('phone key cannot send', (await claude(ali.app.mailboxKey, 'GET', '')).status, 403);
is('send key cannot fetch', (await phone({ app: { mailboxKey: ali.send } }, 'GET', '/a/job.json')).status, 403); is('no user named ../', (await claude('../x.' + '0'.repeat(64), 'GET', '')).status, 403);
console.log('number'); let r = await kit(ali, 'send', 'a1', opt, vid); is('cannot send before the phone is ready', [r.code, /not set up yet/.test(r.out)], [1, true]);
is('foreign number refused', (await phone(ali, 'PUT', '/number', '{"number":"4512345678"}')).status, 400); is('no text sent so far', texts.length, 0);
is('number taken', (await phone(ali, 'PUT', '/number', '{"number":"8801712345678","arrived":false}')).status, 200); is('test text', [texts[0].to, texts[0].msg.split(' ')[1], good(ali, texts[0].msg)], ['8801712345678', 'number-ok', true]);
is('not ready until it arrived', JSON.parse((await kit(ali, 'check')).out).phoneReady, false); is('other number cannot be confirmed', (await phone(ali, 'PUT', '/number', '{"number":"8801812345678","arrived":true}')).status, 409);
await phone(ali, 'PUT', '/number', '{"number":"8801712345678","arrived":true}'); is('ready', JSON.parse((await kit(ali, 'check')).out).phoneReady, true);
console.log('sending'); r = await kit(ali, 'send', 'a1', opt, vid); is('sent with one command', [r.code, r.out.trim()], [0, '{"state": "phone told"}']); is('secret text', [texts.length, texts[1].msg.split(' ')[1], good(ali, texts[1].msg), good(bina, texts[1].msg)], [2, 'a1', true, false]);
const order = await (await phone(ali, 'GET', '/a1/job.json')).json(); is('details arrive', [order.title, order.size], [O.title, 3e6]);
is('video exact', Buffer.from(await (await phone(ali, 'GET', '/a1/video.mp4')).arrayBuffer()).equals(video), true); r = await phone(ali, 'GET', '/a1/video.mp4', undefined, { Range: 'bytes=1000000-' }); is('carries on half-way', [r.status, Buffer.from(await r.arrayBuffer()).equals(video.subarray(1e6))], [206, true]);
is('another user cannot see it', (await phone(bina, 'GET', '/a1/video.mp4')).status, 404); is('same name twice', (await kit(ali, 'send', 'a1', opt, vid)).code, 1); r = await kit(ali, 'send', 'a2', opt, vid); is('same video, other name', [r.code, /already sent as "a1"/.test(r.out)], [1, true]);
is('no extra texts', texts.length, 2); is('status', JSON.parse((await kit(ali, 'status', 'a1')).out).state, 'waiting for the phone'); is('again', [(await kit(ali, 'again', 'a1')).code, texts.length], [0, 3]);
console.log('results'); await phone(ali, 'PUT', '/a1/result.json', '{"ok":false,"error":"no luck"}'); is('failed shown', JSON.parse((await kit(ali, 'status', 'a1')).out).error, 'no luck'); is('video kept after a failure', !!(await box.head('v/ali/a1/video.mp4')), true);
await phone(ali, 'PUT', '/a1/result.json', '{"ok":false,"error":"check YouTube by hand, not sending twice"}'); is('unsure: again refused', (await kit(ali, 'again', 'a1')).code, 1); is('unsure: new name refused', (await kit(ali, 'send', 'a3', opt, vid)).code, 1);
await phone(ali, 'PUT', '/a1/result.json', '{"ok":true,"videoId":"abc"}'); r = JSON.parse((await kit(ali, 'status', 'a1')).out); is('uploaded', [r.state, r.videoId], ['uploaded', 'abc']); is('video deleted here', (await box.list({ prefix: 'v/ali/a1/' })).objects.length, 0);
await phone(ali, 'PUT', '/a1/result.json', '{"ok":false}'); is('stays uploaded', JSON.parse((await kit(ali, 'status', 'a1')).out).state, 'uploaded'); is('again refused after success', (await kit(ali, 'again', 'a1')).code, 1);
console.log('mistakes'); const n = texts.length; let i = 0; for (const [what, o] of Object.entries({ 'no aiContent': { ...O, aiContent: undefined }, 'typo': { ...O, tilte: 1 }, '<b> in title': { ...O, title: '<b>' }, 'long title': { ...O, title: 'x'.repeat(101) }, 'schedule without time': { ...O, visibility: 'schedule' }, 'time in the past': { ...O, visibility: 'schedule', publishAt: '2020-01-01T10:00:00Z' }, 'Public': { ...O, visibility: 'Public' } })) { options(o); fs.writeFileSync(vid, crypto.randomBytes(1000)); is(what + ' refused', (await kit(ali, 'send', 'm' + i++, opt, vid)).code, 1); }
is('mistakes cost no texts', texts.length, n);
console.log('big file, picture, text company trouble'); const big = crypto.randomBytes((50 << 20) + 5000); fs.writeFileSync(vid, big); fs.writeFileSync(path.join(tmp, 'my pic.png'), 'PNG'); options({ ...O, thumbnail: 'my pic.png' });
smsAnswer = { error: 417, msg: 'no money topsecretsms' }; r = await kit(ali, 'send', 'big', opt, vid); is('told that no text went out', [r.code, /no money/.test(r.out), r.out.includes('topsecretsms')], [1, true, false]); smsAnswer = { error: 0 };
is('again works', (await kit(ali, 'again', 'big')).code, 0); is('big video exact', Buffer.from(await (await phone(ali, 'GET', '/big/video.mp4')).arrayBuffer()).equals(big), true); is('picture', await (await phone(ali, 'GET', '/big/thumbnail.png')).text(), 'PNG');
console.log('daily limit'); for (let k = 0; k < 6; k++) r = await kit(ali, 'again', 'big'); is('stops at 8 texts', [r.code, /limit of 8/.test(r.out), texts.length], [1, true, 8]);
if (process.env.CORE_CP) { // the app's own code does a whole trip against this endpoint (CORE_CP = gradle :core:testCp)
  console.log('the app itself'); await phone(bina, 'PUT', '/number', '{"number":"8801712345678"}'); await phone(bina, 'PUT', '/number', '{"number":"8801712345678","arrived":true}'); fs.writeFileSync(vid, video); options(O); await kit(bina, 'send', 'j', opt, vid);
  const f = path.join(tmp, 'hold'); fs.writeFileSync(f, JSON.stringify({ base, bina: bina.app })); fs.writeFileSync(f + '.sms', texts.at(-1).msg); const x = await run('java', ['-Dhold=' + f, '-cp', process.env.CORE_CP, 'org.junit.runner.JUnitCore', 'up.EndpointTest'], { JAVA_TOOL_OPTIONS: '', _JAVA_OPTIONS: '' });
  if (x.code) console.log(x.out.slice(0, 1500)); is('app fetched, uploaded and reported', [x.code, JSON.parse((await kit(bina, 'status', 'j')).out).state], [0, 'uploaded']);
}
await mf.dispose(); sms.close(); fs.rmSync(tmp, { recursive: true }); console.log(bad ? `${bad} WRONG` : 'ALL OK'); process.exit(bad ? 1 : 0);
