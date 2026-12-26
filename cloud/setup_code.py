#!/usr/bin/env python3
"""Makes the one-time set-up code to paste into the app, and the cloud's own settings file.
  setup_code.py --mailbox https://mailbox.NAME.workers.dev/mail --client-id ... --client-secret ... --phone 8801... --sms-url '...{to}...{text}...'
More phones: run it once per phone with its own --file, and --same-mailbox-as FILE-OF-THE-FIRST-PHONE. Each phone gets its own secret text key."""
import argparse, base64, json, os, re, secrets
a = argparse.ArgumentParser(); [a.add_argument(x, required=True) for x in ('--mailbox', '--phone')]; a.add_argument('--client-id', help='Google client. With --channel: YT_CLIENT_ID. New channel: a TV-type one, or YT_TV_CLIENT_ID'); a.add_argument('--client-secret', help='same, YT_CLIENT_SECRET or YT_TV_CLIENT_SECRET'); a.add_argument('--sms-url', default=''); a.add_argument('--channel', help='name of a channel already signed in: takes YT_REFRESH_NAME from the environment'); a.add_argument('--out', help='write the app code to this private file, do not show it'); a.add_argument('--file', default='uploader-secrets.json'); a.add_argument('--same-mailbox-as'); n = a.parse_args()
n.phone = re.sub(r'[\s+()-]', '', n.phone); n.phone = '88' + n.phone if n.phone.startswith('01') else n.phone
if not re.fullmatch(r'[1-9]\d{9,14}', n.phone): raise SystemExit("Ask for the phone's number first (like 017... or 8801...). The secret text goes to it.")
if n.phone.startswith('880') and not re.fullmatch(r'8801[3-9]\d{8}', n.phone): raise SystemExit('That Bangladeshi number has the wrong length. Check it.')
if os.path.exists(n.file): raise SystemExit(n.file + ' already exists. Not overwriting your keys.')
kind = 'YT_' if n.channel else 'YT_TV_'
n.client_id = n.client_id or os.environ.get(kind + 'CLIENT_ID'); n.client_secret = n.client_secret or os.environ.get(kind + 'CLIENT_SECRET')
if not (n.client_id and n.client_secret): raise SystemExit('Client ID or secret missing. A new channel needs a Google client of type "TVs and Limited Input devices" (a Desktop one cannot sign in on the phone).')
refresh = os.environ.get('YT_REFRESH_' + n.channel.upper()) if n.channel else ''
if n.channel and not refresh: raise SystemExit('No saved YouTube permission for ' + n.channel)
k, t = secrets.token_hex(32), secrets.token_hex(32)
if n.same_mailbox_as:
    first = json.load(open(n.same_mailbox_as)); k = first['mailboxKey']
    if first['mailbox'] != n.mailbox: raise SystemExit('The mailbox address is not the same as the first phone\'s.')
fd = os.open(n.file, os.O_WRONLY | os.O_CREAT, 0o600)
with os.fdopen(fd, 'w') as f: json.dump({'mailbox': n.mailbox, 'mailboxKey': k, 'triggerKey': t, 'phone': n.phone, 'smsUrl': n.sms_url, 'channel': n.channel or ''}, f, indent=1)
code = {'mailbox': n.mailbox, 'mailboxKey': k, 'triggerKey': t, 'clientId': n.client_id, 'clientSecret': n.client_secret}
if refresh: code.update(refreshToken=refresh, channel=n.channel)
code = 'UP1.' + base64.urlsafe_b64encode(json.dumps(code).encode()).decode()
if n.out:
    with os.fdopen(os.open(n.out, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), 'w') as f: f.write(code + '\n')
    print('Saved. Nothing secret shown.')
else:
    print(('Same mailbox KEY as before, nothing to change there.' if n.same_mailbox_as else 'Mailbox KEY (put it in the Worker as the secret named KEY):\n' + k) + '\n\nPaste this into the app:\n' + code)
