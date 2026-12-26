// Passes our secret text on to sms.bd. The sms.bd key comes in the X-Sms-Key header and is never stored or logged.
// It can only do two things: show the balance, or send ONE "ytjob" text to ONE Bangladeshi number.
export default {
  async fetch(req) {
    const say = (code, msg) => Response.json({ error: code, msg }, { status: code });
    const key = req.headers.get('X-Sms-Key'), path = new URL(req.url).pathname;
    if (!key) return say(403, 'no key');
    let url = 'https://api.sms.net.bd/user/balance/', body = { api_key: key };
    if (path === '/send' && req.method === 'POST') {
      let j; try { j = await req.json(); } catch { return say(400, 'bad request'); }
      if (!/^8801[3-9]\d{8}$/.test(j.to || '')) return say(400, 'bad number');
      if (!/^ytjob [A-Za-z0-9_-]{1,40} \d{8} [0-9a-f]{32}$/.test(j.msg || '')) return say(400, 'bad text');
      url = 'https://api.sms.net.bd/sendsms'; body = { api_key: key, to: j.to, msg: j.msg };
    } else if (path !== '/balance') return say(404, 'not found');
    const r = await fetch(url, { method: 'POST', body: new URLSearchParams(body) });
    return new Response((await r.text()).replaceAll(key, '***'), { status: r.status, headers: { 'Content-Type': 'application/json' } });
  }
};
