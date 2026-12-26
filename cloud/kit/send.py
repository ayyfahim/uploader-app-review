#!/usr/bin/env python3
"""Sends a finished video to the owner's phone, which puts it on YouTube.
  send.py check                              is everything ready?
  send.py send NAME options.json video.mp4   send a video (NAME: small letters, numbers and -)
  send.py status NAME                        how did it go?
  send.py again NAME                         wake the phone again for a video that was already sent"""
import hashlib, json, os, sys, time, urllib.error, urllib.parse, urllib.request
HERE = os.path.dirname(os.path.abspath(__file__)); PART = 50 << 20
BASE = json.load(open(os.path.join(HERE, 'address.json')))['address'] + '/send'
KEY = os.environ.get('UPLOADER_KEY') or 'filled-in-by-claude-settings'   # normally Claude's settings add the real key by themselves
def call(m, path='', data=None, tries=4):
    for i in range(tries):
        try: return json.loads(urllib.request.urlopen(urllib.request.Request(BASE + path, data=data, method=m, headers={'X-Api-Key': KEY, 'User-Agent': 'uploader-kit', 'Content-Type': 'application/octet-stream'}), timeout=300).read())
        except urllib.error.HTTPError as e:
            t = e.read().decode(errors='replace')
            if e.code < 500 or i == tries - 1:
                try: sys.exit('STOPPED: ' + json.loads(t)['error'])
                except (ValueError, KeyError, TypeError): sys.exit(f'STOPPED: error {e.code} {t[:200]}')
        except OSError as e:
            if i == tries - 1: sys.exit(f'STOPPED: no connection ({e}). Nothing is certain: run "status" before trying again.')
        time.sleep(2 ** i)
def put(job, path, name):
    with open(path, 'rb') as f:
        if os.path.getsize(path) <= PART: call('PUT', f'/{job}/{name}', f.read()); return
        q = urllib.parse.quote(call('POST', f'/{job}/{name}?start', b'')['id'], safe=''); parts = []
        while b := f.read(PART): parts.append(call('PUT', f'/{job}/{name}?id={q}&part={len(parts) + 1}', b)); print(f'sent {f.tell() * 100 // os.path.getsize(path)}%')
        call('POST', f'/{job}/{name}?finish={q}', json.dumps(parts).encode())
def main(a):
    if a[:1] == ['check'] and len(a) == 1: print(json.dumps(call('GET')))
    elif a[:1] == ['status'] and len(a) == 2: print(json.dumps(call('GET', '/' + a[1])))
    elif a[:1] == ['again'] and len(a) == 2: print(json.dumps(call('POST', f'/{a[1]}?again', b'', tries=1)))
    elif a[:1] == ['send'] and len(a) == 4:
        job, o, h = a[1], json.load(open(a[2])), hashlib.sha256()
        with open(a[3], 'rb') as f:
            while c := f.read(1 << 20): h.update(c)
        o.update(video='video.mp4', size=os.path.getsize(a[3]), sha256=h.hexdigest())
        if 'thumbnail' in o:
            pic = os.path.join(os.path.dirname(os.path.abspath(a[2])), o['thumbnail']); o['thumbnail'] = 'thumbnail.png' if pic.lower().endswith('.png') else 'thumbnail.jpg'; put(job, pic, o['thumbnail'])
        put(job, a[3], 'video.mp4'); print(json.dumps(call('POST', '/' + job, json.dumps(o).encode(), tries=1)))   # one try only: this one sends a text
    else: sys.exit(__doc__)
if __name__ == '__main__': main(sys.argv[1:])
