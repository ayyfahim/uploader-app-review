#!/usr/bin/env python3
"""Cloud side: turns a finished video into an upload order + the secret "go" text message.
  TRIGGER_KEY=... make_job.py --id my-video-1 --out outbox options.json video.mp4
Then: copy outbox/<id>/ to the private mailbox, and send the printed text to the phone's number."""
import argparse, hashlib, hmac, json, os, re, shutil, sys, time
def seal(key, body): return hmac.new(key.encode(), body.encode(), hashlib.sha256).hexdigest()[:32]
def sms(key, job, minute=None):
    b = f"ytjob {job} {int(time.time() // 60) if minute is None else minute}"; return f"{b} {seal(key, b)}"
def pack(job, options, video, out):
    o = json.load(open(options)); h = hashlib.sha256()
    with open(video, 'rb') as f:
        while c := f.read(1 << 20): h.update(c)
    o.update(video='video.mp4', size=os.path.getsize(video), sha256=h.hexdigest())
    d = os.path.join(out, job); os.makedirs(d, exist_ok=True); shutil.copy(video, d + '/video.mp4')
    if 'thumbnail' in o: t = o['thumbnail']; o['thumbnail'] = os.path.basename(t); shutil.copy(os.path.join(os.path.dirname(options), t), d)
    json.dump(o, open(d + '/job.json', 'w'), ensure_ascii=False, indent=1)
def main():
    a = argparse.ArgumentParser(); a.add_argument('--id', required=True); a.add_argument('--out', default='outbox'); a.add_argument('options'); a.add_argument('video'); n = a.parse_args()
    key = os.environ.get('TRIGGER_KEY', '')
    if len(key) < 32: sys.exit('TRIGGER_KEY must be at least 32 characters')
    if not re.fullmatch(r'[a-z0-9-]{1,40}', n.id): sys.exit('id: small letters, numbers and - only')
    pack(n.id, n.options, n.video, n.out); print(sms(key, n.id))
if __name__ == '__main__': main()
