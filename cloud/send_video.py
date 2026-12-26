#!/usr/bin/env python3
"""The cloud's one command: put the video in the mailbox, then text the phone.
  send_video.py --id my-video-1 options.json video.mp4      send
  send_video.py --id my-video-1 --text-only                 text again (after 'no data'; the phone carries on where it stopped)
  send_video.py --id my-video-1 --result                    how did it go?"""
import argparse, json, os, re, sys, tempfile, time, urllib.error, urllib.parse, urllib.request
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); import make_job
PART = 50 << 20
def main():
    a = argparse.ArgumentParser(); a.add_argument('--id', required=True); a.add_argument('--secrets', default='uploader-secrets.json'); a.add_argument('--text-only', action='store_true'); a.add_argument('--result', action='store_true'); a.add_argument('options', nargs='?'); a.add_argument('video', nargs='?'); n = a.parse_args()
    if not re.fullmatch(r'[a-z0-9-]{1,40}', n.id): sys.exit('id: small letters, numbers and - only')
    c = json.load(open(n.secrets)); base = c['mailbox'] + '/' + n.id + '/'
    def call(m, path, data=None):
        for i in range(4):
            try: return urllib.request.urlopen(urllib.request.Request(base + path, data=data, method=m, headers={'Authorization': 'Bearer ' + c['mailboxKey'], 'User-Agent': 'mailbox-client'}), timeout=300).read()
            except urllib.error.HTTPError as e:
                if e.code < 500 or i == 3: raise
            except urllib.error.URLError:
                if i == 3: raise
            time.sleep(2 ** i)
    if n.result:
        try: print(call('GET', 'result.json').decode())
        except urllib.error.HTTPError as e: print('No result yet.' if e.code == 404 else 'Mailbox error %d' % e.code)
        return
    if not n.text_only:
        with tempfile.TemporaryDirectory() as d:
            make_job.pack(n.id, n.options, n.video, d); d = os.path.join(d, n.id)
            for f in sorted(os.listdir(d), key=lambda x: x == 'job.json'):          # the order goes last, when all else is there
                p = os.path.join(d, f)
                with open(p, 'rb') as h:
                    if os.path.getsize(p) <= PART: call('PUT', f, h.read()); continue
                    i = json.loads(call('POST', f + '?start', b''))['id']; parts = []
                    while b := h.read(PART): parts.append(json.loads(call('PUT', f'{f}?id={urllib.parse.quote(i)}&part={len(parts) + 1}', b)))
                    call('POST', f'{f}?finish={urllib.parse.quote(i)}', json.dumps(parts).encode())
    text = make_job.sms(c['triggerKey'], n.id)
    if not c['smsUrl']: print('Send this text to ' + c['phone'] + ' from any phone, exactly, within 24 hours:\n\n' + text); return
    if '{text}' not in c['smsUrl']:  # our own small helper (sms-worker.js); the cloud adds the sms.bd key by itself
        q = urllib.request.Request(c['smsUrl'], data=json.dumps({'to': c['phone'].lstrip('+'), 'msg': text}).encode(), headers={'Content-Type': 'application/json', 'User-Agent': 'mailbox-client'})
        try: a = json.loads(urllib.request.urlopen(q, timeout=60).read())
        except urllib.error.HTTPError as e: a = json.loads(e.read() or b'{}')
        if a.get('error') != 0: sys.exit('Text NOT sent. The text company said: ' + str(a.get('msg')))
        print('Secret text sent by the text company.'); return
    r = urllib.request.urlopen(c['smsUrl'].replace('{to}', urllib.parse.quote(c['phone'])).replace('{text}', urllib.parse.quote(text)), timeout=60).read().decode(errors='replace')
    print('Text sent. SMS company answered:', r[:300])
if __name__ == '__main__': main()
