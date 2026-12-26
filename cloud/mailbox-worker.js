// The private mailbox: a small free Cloudflare Worker with an R2 storage bucket (binding name: BOX, secret: KEY).
// Nobody gets in without the key. After a good upload the video is deleted by itself.
const same = async (a, b) => { const h = async t => new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(t))); const [x, y] = [await h(a), await h(b)]; let d = 0; for (let i = 0; i < 32; i++) d |= x[i] ^ y[i]; return d === 0; };
export default { async fetch(req, env) {
  if (!env.KEY || env.KEY.length < 32 || !(await same(req.headers.get('Authorization') || '', 'Bearer ' + env.KEY))) return new Response('no', { status: 403 });
  const u = new URL(req.url), m = u.pathname.match(/^\/mail\/([a-z0-9-]{1,40})\/([A-Za-z0-9_][A-Za-z0-9._-]{0,99})$/);
  if (!m) return new Response('bad address', { status: 400 });
  const key = m[1] + '/' + m[2], q = u.searchParams;
  if (req.method === 'GET') {
    const r = req.headers.get('Range')?.match(/^bytes=(\d+)-$/), o = await env.BOX.get(key, r ? { range: { offset: +r[1] } } : {});
    if (!o) return new Response('none', { status: 404 });
    const h = { 'Content-Length': String(r ? o.size - +r[1] : o.size), 'Cache-Control': 'no-store' }; if (r) h['Content-Range'] = `bytes ${r[1]}-${o.size - 1}/${o.size}`;
    return new Response(o.body, { status: r ? 206 : 200, headers: h });
  }
  if (req.method === 'POST' && q.has('start')) return Response.json({ id: (await env.BOX.createMultipartUpload(key)).uploadId });
  if (req.method === 'POST' && q.has('finish')) { await env.BOX.resumeMultipartUpload(key, q.get('finish')).complete(await req.json()); return new Response('ok'); }
  if (req.method === 'PUT' && q.has('id')) return Response.json(await env.BOX.resumeMultipartUpload(key, q.get('id')).uploadPart(+q.get('part'), req.body));
  if (req.method === 'PUT') {
    if (m[2] === 'result.json') {
      const r = await req.json(); r.network = req.cf?.asOrganization || '?'; // which company's internet the phone used: must be the mobile one
      await env.BOX.put(key, JSON.stringify(r));
      if (r.ok) for (const o of (await env.BOX.list({ prefix: m[1] + '/' })).objects) if (o.key !== key) await env.BOX.delete(o.key);
    } else await env.BOX.put(key, req.body);
    return new Response('ok');
  }
  return new Response('no', { status: 405 });
} };
