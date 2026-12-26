---
name: youtube-uploader
description: Put a finished video on this person's YouTube channel through their own phone. Use when they ask to upload, publish or schedule a video on YouTube.
---
# Upload a video to YouTube

You send the video and its details to a private address. It wakes the person's phone, and the phone uploads the video over mobile data. The person does nothing. Use simple words with them.

## Steps
1. Run `python3 send.py check`. It must say `"phoneReady": true`. If not, ask the person to open the Uploader app and finish its steps.
2. Make `options.json`, like `example-options.json`. **Ask the person** if the video is made for kids, if it is AI-made, and if it should be public, unlisted, private or scheduled. Never guess these. Times are in UTC.
3. Run `python3 send.py send NAME options.json video.mp4`. Pick a new NAME for each video, like `cat-video-1`.
4. Wait some minutes, then run `python3 send.py status NAME` until it says `uploaded` or `failed`.

## If something goes wrong
- **"phone was not told"**, or still "waiting for the phone" after 30 minutes: check that the phone is on and has data, then run `python3 send.py again NAME`. It carries on where it stopped.
- **"failed"**: tell the person the reason. If it says to check YouTube by hand, stop. Do not send the video again until the person has looked at their channel.
- **"already sent"**: do not work around it. It stops the same video from going up twice.

## The key
The key belongs in Claude's settings: a network secret for the address in `address.json`, header `X-Api-Key`, nothing in front of it. Never ask for it in chat, and never write it in a file. "wrong key" means it is missing there.

## Never
Do not upload to YouTube in any other way, and never open the channel's Google account yourself.
