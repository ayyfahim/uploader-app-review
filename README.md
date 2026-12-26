# Uploader (code for review)

A small personal Android app. It puts the owner's own videos on their YouTube channel, using mobile data. **One SMS tells the phone that a video is ready.**

This is a temporary public copy of the code, version 1.4, so the SMS provider can check what the messages are for.

## The SMS
```
ytjob <job name> <time in minutes> <32-character seal>
```
- One text for each video, and one test text during set-up.
- At most 10 texts a day for each user by default.
- It is not an OTP, a login code or advertising. It has no links.
- The seal is an HMAC-SHA256 code, so nobody else can start an upload.

## Where to look
| File | What it does |
|---|---|
| [`cloud/endpoint-worker.js`](cloud/endpoint-worker.js) | Sends the SMS (function `text`) and applies the daily limit |
| [`cloud/sms-worker.js`](cloud/sms-worker.js) | Another small sender. It only accepts `ytjob` texts to Bangladeshi numbers |
| [`app/src/main/java/up/app/SmsReceiver.java`](app/src/main/java/up/app/SmsReceiver.java) | Receives the SMS on the phone. Other texts are ignored |
| [`core/src/main/java/up/Trigger.java`](core/src/main/java/up/Trigger.java) | Checks the seal, the age of the text, and that it was not used before |
| [`core/src/main/java/up/Runner.java`](core/src/main/java/up/Runner.java) | Switches to mobile data, uploads, and switches back |
| [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) | Every permission the app asks for |

## Keys are not in this repo
The real values are kept outside the code. [`.env.example`](.env.example) lists their names. Numbers and keys in the test files are made up.

## Build
Needs Java 17, Gradle and the Android SDK.
```
gradle :app:assembleDebug
```
The app also needs the free helper app Shizuku and a private set-up code from the owner. Without the code it stops at step 3 of the set-up.
