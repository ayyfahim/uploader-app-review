// THE ENDPOINT: other people's Claude sends a finished video here, this tells their phone, the phone fetches it and puts it on YouTube.
// Every user has two keys: a SEND key (their Claude: may only send and ask how it went) and a PHONE key (the app: may only fetch and report).
// Storage (R2, binding BOX):  u/<user>.json user  ·  v/<user>/<job>/<file> big files (gone after upload)  ·  o/<user>/<job>/job.json + result.json
//                             h/<user>/<sha256> which job a video belongs to  ·  c/<user>/<day>/<nr> texts sent.   Secret: SMS_KEY (sms.bd)
const enc = new TextEncoder(), hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');
const sha = async t => hex(await crypto.subtle.digest('SHA-256', enc.encode(t)));
const same = (a, b) => { if (typeof a !== 'string' || a.length !== b.length) return false; let d = 0; for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i); return d === 0; };
const FILE = /^[A-Za-z0-9_][A-Za-z0-9._-]{0,99}$/, ID = /^[a-z0-9-]{1,40}$/, NUMBER_JOB = 'number-ok';
class No extends Error { constructor(code, msg) { super(msg); this.code = code; } }
const say = (o, code = 200) => Response.json(o, { status: code, headers: { 'Cache-Control': 'no-store' } });
const read = async (env, k) => { const o = await env.BOX.get(k); return o ? o.json() : null; };
const save = (env, k, o) => env.BOX.put(k, JSON.stringify(o));

/** Key = <user>.<64 letters>. Only a fingerprint of it is stored. */
async function who(env, key, kind) {
  const m = /^([a-z0-9-]{1,30})\.[0-9a-f]{64}$/.exec(key || ''), u = m && await read(env, `u/${m[1]}.json`);
  if (!u || u.off || !same(u[kind], await sha(key))) throw new No(403, 'wrong key');
  return { ...u, name: m[1] };
}
async function body(req, max = 100000) {
  const t = await req.text(); if (t.length > max) throw new No(413, 'too big');
  try { const j = JSON.parse(t); if (j && typeof j === 'object' && !Array.isArray(j)) return j; } catch { } throw new No(400, 'that is not valid JSON');
}

// ---------- the same rules as Job.java in the app, so mistakes are found before the phone is woken up ----------
const OPTIONS = 'video size sha256 title description tags category visibility publishAt madeForKids aiContent paidPromotion notifySubscribers embeddable showLikes license language audioLanguage recordingDate thumbnail playlist'.split(' ');
export function check(j, now) {
  const bad = m => { throw new No(400, m); }, len = s => [...s].length;
  const text = (what, s, max) => { if (typeof s !== 'string') bad(what + ' must be text'); if (len(s) > max) bad(`${what} is too long (max ${max})`); if (/[<>]/.test(s)) bad(what + " can't contain < or >"); };
  for (const k in j) if (!OPTIONS.includes(k)) bad('unknown option: ' + k);
  if (!FILE.test(j.video || '')) bad('video: file name missing or not allowed'); if ('thumbnail' in j && !FILE.test(j.thumbnail || '')) bad('thumbnail: bad file name');
  if (!Number.isSafeInteger(j.size) || j.size <= 0) bad('size missing'); if (!/^[0-9a-f]{64}$/.test(j.sha256 || '')) bad('sha256 missing');
  text('title', j.title, 100); if (!j.title.trim()) bad('title missing'); if ('description' in j) text('description', j.description, 5000);
  if (!['public', 'unlisted', 'private', 'schedule'].includes(j.visibility)) bad('visibility must be public, unlisted, private or schedule');
  if ((j.visibility === 'schedule') !== ('publishAt' in j)) bad('publishAt goes with visibility=schedule, and only then');
  if ('publishAt' in j) { if (!/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ$/.test(j.publishAt) || isNaN(Date.parse(j.publishAt))) bad('publishAt must look like 2027-01-31T18:00:00Z'); if (Date.parse(j.publishAt) < now + 30 * 60000) bad('publishAt must be at least 30 minutes from now'); }
  for (const k of ['madeForKids', 'aiContent']) if (typeof j[k] !== 'boolean') bad(k + ' must be true or false. Ask the person, do not guess');
  for (const k of ['paidPromotion', 'notifySubscribers', 'embeddable', 'showLikes']) if (k in j && typeof j[k] !== 'boolean') bad(k + ' must be true or false');
  for (const k of ['category', 'language', 'audioLanguage', 'recordingDate', 'playlist']) if (k in j) text(k, j[k], 100);
  if ('license' in j && !['youtube', 'creativeCommon'].includes(j.license)) bad('license must be youtube or creativeCommon');
  if ('tags' in j) { if (!Array.isArray(j.tags)) bad('tags must be a list'); let n = 0; j.tags.forEach((s, i) => { text('tag', s, 100); n += s.length + (s.includes(' ') ? 2 : 0) + (i ? 1 : 0); }); if (n > 500) bad('tags are too long together (max 500)'); }
}

// ---------- the secret text ----------
async function seal(key, t) { const k = await crypto.subtle.importKey('raw', enc.encode(key), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']); return hex(await crypto.subtle.sign('HMAC', k, enc.encode(t))).slice(0, 32); }
async function text(env, u, phone, job, now) {
  const day = new Date(now).toISOString().slice(0, 10), used = (await env.BOX.list({ prefix: `c/${u.name}/${day}/` })).objects.length, max = u.textsPerDay || 10;
  if (used >= max) throw new No(429, `Today's limit of ${max} texts is used up. Try again tomorrow.`);
  await env.BOX.put(`c/${u.name}/${day}/${crypto.randomUUID()}`, '');
  const t = `ytjob ${job} ${Math.floor(now / 60000)}`, msg = `${t} ${await seal(u.triggerKey, t)}`; let a;
  try { a = await (await fetch(env.SMS_URL || 'https://api.sms.net.bd/sendsms', { method: 'POST', body: new URLSearchParams({ api_key: env.SMS_KEY, to: phone, msg }) })).json(); } catch { throw new No(502, 'The text company did not answer clearly. The text may or may not have been sent.'); }
  if (a.error !== 0) throw new No(502, 'Text NOT sent. The text company said: ' + String(a.msg).replaceAll(env.SMS_KEY, '***').slice(0, 200));
}

// ---------- their Claude ----------
async function send(req, env, url, now) {
  const u = await who(env, req.headers.get('X-Api-Key'), 'sendKey'), [, , job, file, ...more] = url.pathname.split('/'), q = url.searchParams;
  const phone = await read(env, `p/${u.name}.json`), ready = !!phone?.ok;
  if (!job) return say({ user: u.name, phoneReady: ready });
  if (!ID.test(job) || job === NUMBER_JOB || more.length || (file !== undefined && !FILE.test(file))) throw new No(400, 'job name: small letters, numbers and - only');
  const o = `o/${u.name}/${job}/`, v = `v/${u.name}/${job}/`, old = await read(env, o + 'job.json'), result = await read(env, o + 'result.json');
  if (req.method === 'GET' && !file) return old ? say({ state: !result ? 'waiting for the phone' : result.ok ? 'uploaded' : 'failed', ...result }) : say({ state: 'unknown job' }, 404);
  if (req.method === 'POST' && !file && q.has('again')) {
    if (!old) throw new No(404, 'unknown job'); if (result?.ok) throw new No(409, 'This video is already on YouTube. Nothing was sent.');
    if (old.publishAt && Date.parse(old.publishAt) < now + 15 * 60000) throw new No(409, 'The scheduled time is over. Ask the person for a new time and send it under a new name.');
    if (/by hand|not sending twice/.test(result?.error || '')) throw new No(409, 'Look at the YouTube channel by hand first. Not sending it again.');
    await text(env, u, phone.number, job, now); if (result) await env.BOX.delete(o + 'result.json'); return say({ state: 'phone told again' });
  }
  if (old) throw new No(409, 'This job name is used already. To wake the phone again use ?again. For another video use another name.');
  if (!ready) throw new No(409, 'The phone is not set up yet. Open the Uploader app and finish its steps.');
  if (file) {
    if (file === 'job.json' || file === 'result.json') throw new No(400, 'that file name is not allowed');
    if (req.method === 'POST' && q.has('start')) return say({ id: (await env.BOX.createMultipartUpload(v + file)).uploadId });
    if (req.method === 'POST' && q.has('finish')) { let parts; try { parts = JSON.parse(await req.text()); } catch { throw new No(400, 'bad list of parts'); } await env.BOX.resumeMultipartUpload(v + file, q.get('finish')).complete(parts); return say({ ok: true }); }
    if (req.method === 'PUT' && q.has('id')) return say(await env.BOX.resumeMultipartUpload(v + file, q.get('id')).uploadPart(+q.get('part'), req.body));
    if (req.method === 'PUT') { await env.BOX.put(v + file, req.body); return say({ ok: true }); }
    throw new No(405, 'not allowed');
  }
  if (req.method !== 'POST') throw new No(405, 'not allowed');
  const j = await body(req); check(j, now);
  const there = await env.BOX.head(v + j.video); if (!there) throw new No(400, 'Send the video file first.'); if (there.size !== j.size) throw new No(400, 'The video did not arrive completely. Send it again.');
  if (j.thumbnail && !(await env.BOX.head(v + j.thumbnail))) throw new No(400, 'Send the thumbnail file first.');
  // Never the same video twice: fine only if the first try surely did not reach YouTube.
  const h = `h/${u.name}/${j.sha256}`, first = await read(env, h);
  if (first && first.job !== job) { const r = await read(env, `o/${u.name}/${first.job}/result.json`); if (!r || r.ok || /by hand|not sending twice/.test(r.error || '')) throw new No(409, `This same video was already sent as "${first.job}". Not sending it twice.`); }
  if (!(await env.BOX.put(o + 'job.json', JSON.stringify(j), { onlyIf: { etagDoesNotMatch: '*' } }))) throw new No(409, 'This job was sent a moment ago.');
  await save(env, h, { job });
  try { await text(env, u, phone.number, job, now); } catch (e) { if (e instanceof No) return say({ state: 'saved, but the phone was not told', error: e.message }, e.code); throw e; }
  return say({ state: 'phone told' });
}

// ---------- the phone ----------
async function mail(req, env, url, now) {
  const u = await who(env, (req.headers.get('Authorization') || '').replace(/^Bearer /, ''), 'phoneKey'), [, , job, file, ...more] = url.pathname.split('/');
  if (job === 'number' && !file && req.method === 'PUT') { // set-up: "this is my number" sends a test text; "it arrived" makes it count
    const j = await body(req), k = `p/${u.name}.json`, p = await read(env, k);
    if (j.arrived === true) { if (!p?.next || p.next !== j.number) throw new No(409, 'start again'); await save(env, k, { number: p.next, ok: true }); return say({ ok: true }); }
    if (!/^8801[3-9]\d{8}$/.test(j.number || '')) throw new No(400, 'That is not a Bangladeshi mobile number.');
    await save(env, k, { ...p, next: j.number }); await text(env, u, j.number, NUMBER_JOB, now); return say({ ok: true });
  }
  if (!ID.test(job || '') || !FILE.test(file || '') || more.length) throw new No(400, 'bad address');
  const o = `o/${u.name}/${job}/`, v = `v/${u.name}/${job}/`;
  if (req.method === 'PUT' && file === 'result.json') {
    if (!(await env.BOX.head(o + 'job.json'))) throw new No(404, 'unknown job');
    const r = await body(req); r.network = req.cf?.asOrganization || '?'; // whose internet the phone used: must be the mobile company
    if ((await read(env, o + file))?.ok && !r.ok) return say({ ok: true }); // a finished upload stays finished
    await save(env, o + file, r); if (r.ok) for (const x of (await env.BOX.list({ prefix: v })).objects) await env.BOX.delete(x.key);
    return say({ ok: true });
  }
  if (req.method !== 'GET') throw new No(405, 'not allowed');
  const m = req.headers.get('Range')?.match(/^bytes=(\d+)-$/), key = (file === 'job.json' ? o : v) + file;
  if (file !== 'job.json' && !(await env.BOX.head(o + 'job.json'))) throw new No(404, 'none');
  const x = await env.BOX.get(key, m ? { range: { offset: +m[1] } } : {}); if (!x) throw new No(404, 'none');
  const h = { 'Content-Length': String(m ? x.size - +m[1] : x.size), 'Cache-Control': 'no-store' }; if (m) h['Content-Range'] = `bytes ${m[1]}-${x.size - 1}/${x.size}`;
  return new Response(x.body, { status: m ? 206 : 200, headers: h });
}

export default { async fetch(req, env) {
  const url = new URL(req.url), way = url.pathname.split('/')[1];
  try {
    if (!env.SMS_KEY) throw new No(500, 'SMS_KEY is not set');
    if (way === 'send') return await send(req, env, url, Date.now()); if (way === 'mail') return await mail(req, env, url, Date.now());
    throw new No(404, 'not found');
  } catch (e) { return e instanceof No ? say({ error: e.message }, e.code) : say({ error: 'something went wrong here, try again' }, 500); }
} };
