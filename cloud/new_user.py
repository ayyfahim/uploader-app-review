#!/usr/bin/env python3
"""Makes everything for ONE new user of the endpoint. Shows nothing secret on the screen.
  new_user.py --name rahim --address https://uploader.NAME.workers.dev --out private/rahim   (Google client: YT_TV_CLIENT_ID and YT_TV_CLIENT_SECRET)
In the --out folder:
  app-code.txt       paste into the app                         (secret)
  claude-key.txt     goes in the user's Claude settings         (secret)
  user.json          put in the bucket as u/NAME.json           (secret)
  youtube-uploader.zip   the kit for the user's Claude          (nothing secret in it)"""
import argparse, base64, hashlib, json, os, re, secrets, zipfile
a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
for x in ('--name', '--address', '--out'): a.add_argument(x, required=True)
a.add_argument('--client-id', default=os.environ.get('YT_TV_CLIENT_ID')); a.add_argument('--client-secret', default=os.environ.get('YT_TV_CLIENT_SECRET')); a.add_argument('--texts-per-day', type=int, default=10); n = a.parse_args()
if not re.fullmatch(r'[a-z0-9-]{1,30}', n.name): raise SystemExit('name: small letters, numbers and - only')
n.address = n.address.rstrip('/')
if not re.fullmatch(r'https://[a-z0-9.-]+', n.address): raise SystemExit('address must look like https://uploader.NAME.workers.dev')
if not (n.client_id and n.client_secret): raise SystemExit('Google client missing (type "TVs and Limited Input devices").')
if n.texts_per_day < 1: raise SystemExit('texts per day must be 1 or more')
os.makedirs(n.out, mode=0o700)   # stops if it exists: never overwrite keys
def put(name, text):
    with os.fdopen(os.open(os.path.join(n.out, name), os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), 'w') as f: f.write(text)
send, phone, trigger = (n.name + '.' + secrets.token_hex(32), n.name + '.' + secrets.token_hex(32), secrets.token_hex(32)); fp = lambda k: hashlib.sha256(k.encode()).hexdigest()
put('user.json', json.dumps({'sendKey': fp(send), 'phoneKey': fp(phone), 'triggerKey': trigger, 'textsPerDay': n.texts_per_day}))
put('claude-key.txt', send + '\n')
put('app-code.txt', 'UP1.' + base64.urlsafe_b64encode(json.dumps({'mailbox': n.address + '/mail', 'mailboxKey': phone, 'triggerKey': trigger, 'clientId': n.client_id, 'clientSecret': n.client_secret, 'askNumber': True}).encode()).decode() + '\n')
kit = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'kit')
with zipfile.ZipFile(os.path.join(n.out, 'youtube-uploader.zip'), 'w', zipfile.ZIP_DEFLATED) as z:
    for f in ('SKILL.md', 'send.py', 'example-options.json'): z.write(os.path.join(kit, f), 'youtube-uploader/' + f)
    z.writestr('youtube-uploader/address.json', json.dumps({'address': n.address}))
print('Made. Nothing secret shown. Next: put user.json in the bucket as u/' + n.name + '.json')
