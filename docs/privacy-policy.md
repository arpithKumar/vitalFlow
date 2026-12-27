---
title: VitalFlow Privacy Policy
---

# VitalFlow Privacy Policy

**Effective date:** [to be set on publication]

VitalFlow is a personal health tracker for Android. This policy explains what the app collects, where
it goes, and the choices you have. It describes the app as it works today; if that changes, this page
changes first.

**Contact:** arpithk3@gmail.com

## In short

- Your health records are stored on your phone and, if you use backup, in your own cloud account.
- VitalFlow has no ads, sells no data, and shares nothing for marketing.
- AI features send what they need to Google Gemini using an API key **you** provide.
- Crash reports are off unless you turn them on.

## What VitalFlow stores

**On your phone**

- Health entries you add: water, medications and doses taken, vitals (heart rate, blood pressure,
  oxygen, weight), sleep, mood, menstrual cycle and symptoms, food logs, and workouts (exercises,
  sets, reps and weights, your routines and any exercises you add).
- Photos you choose to scan (meals, prescriptions). Prescription photos are kept in the app's private
  storage so you can see them again.
- A profile photo, if you choose one (taken or picked by you), kept in the app's private storage.
- Readings from Health Connect, if you allow it (see below).
- Your Medical ID, if you fill it in: up to three emergency contacts (name, relationship, phone
  number), blood type, allergies and conditions. You can pick a contact from your phone's contacts;
  only the one you pick is read, and VitalFlow never reads your contact list.
- People you look after, if you add any (for example a parent or child): their name, relationship,
  year of birth and colour, and the medicines, readings, water, mood and cycle days you log for
  them, including workouts. They don't use VitalFlow themselves and need no account; you enter everything. Steps and
  sleep from your phone or watch are always recorded as yours.
- Settings such as goals, reminders and theme. Your Gemini API key is stored encrypted with the Android
  Keystore.

Other apps cannot read this storage.

**Your account**

To sign in, VitalFlow uses Firebase Authentication from Google, with either your email and a password
or your Google account. Firebase stores your email address, and for Google sign-in your name and
profile photo. VitalFlow never sees your password.

**Cloud backup**

When you sync, your medications, vitals, daily stats, cycle logs, food logs, workouts and routines, the people you look
after and what you logged for them, and a small copy of your profile photo (if you chose one) are
copied to Google Cloud Firestore under your account, along
with your settings and Medical ID, so you can restore them on this or another phone. Only your
signed-in account can read or change them.

## Health Connect

If you allow it, VitalFlow **reads** your steps, heart rate and sleep from Health
Connect, to show your day and keep your trends, and your blood pressure, blood oxygen (SpO2) and weight
readings, which it adds to your Vitals (readings from the last 30 days, then new ones as they arrive), and
your exercise sessions recorded by other apps (runs, rides, yoga…), which it shows in Fitness (you can turn
this off in Fitness settings). It never writes to Health Connect. You can allow or
revoke each type at any time in Health Connect. Where your phone supports it, VitalFlow also asks to
read in the background, so your summary stays current; this is optional.

Health Connect data is used only to provide these features to you. It is not used for advertising,
not sold, and not shared with anyone else, except as described under "AI features" when you use
them. The use of information received from Health Connect adheres to the Health Connect Permissions
policy, including the Limited Use requirements.

## AI features

Tips, the chat assistant (VitalFlow Assistant), the training coach in Fitness, meal and prescription scans, voice logging and health reports use
Google's Gemini API, with an API key that you create and enter yourself. Nothing is sent until you say
yes: the app asks before the first AI feature runs, and **Settings > Privacy & account > AI features**
turns them off again at any time. Without AI, tips come from the app itself. When one of these features runs, the
app sends Google what it needs: for example your recent stats, cycle logs, medications, workouts (exercise names, sets
and weights), your message, or the photo you chose. Google processes it under the terms that apply to your API key. VitalFlow
keeps no copy on any server of its own. Only the areas you track in **Settings > Focus areas** are
sent: an area you turned off (for example Cycle or Medicines) is never included, though its logs stay on
your phone.

AI features only ever work on your own health. Nothing you log for a family member is sent to
Gemini: while you are looking at someone else's data the assistant stays closed and says so. The one
exception is scanning a family member's prescription: only the photo you choose is sent, so the
medicines on it can be filled in for you to check.

The app does not send your name or account details with AI requests. If a chat message or a voice
log looks like it describes an emergency (for example chest pain, an overdose or thoughts of
self-harm), the app sends nothing to Gemini and shows emergency numbers instead. To pick the right
numbers it reads which country the phone's mobile network or SIM is from (or the phone's language
region); this stays on the phone.

If you rate an AI reply or report a problem with it, VitalFlow saves the rating, the reason, the
feature, the AI model and the date in your own cloud account. Your question is never saved. The
reply is saved only with a report, and only if you leave "Include this reply" ticked. This is used
to find and fix unsafe answers, and is deleted with your account.

AI answers can be wrong and are not medical advice. Talk to a health professional about decisions
that affect your health.

## Medical ID and emergency contacts

Your Medical ID appears on the emergency card, and on the lock screen only if you turn that on in
Settings. On the lock screen anyone holding your phone can read it, including your contacts' numbers;
the setting says so.

The emergency card can call your contacts or open your messaging app with "I need help" and a map
link to where you are. Your location is read only when you tap that button, once, on the phone; the
app asks for location permission the first time. VitalFlow never sends the message itself: your
messaging app opens and you press Send. Your location is not stored, not sent to VitalFlow or to
Gemini, and never read in the background.

## App settings from Firebase

At start-up the app checks Firebase Remote Config for a few settings set by VitalFlow: whether AI
features are paused, which AI model to fall back to, and corrections to emergency numbers. Firebase
receives an app installation ID for this. No health records and no account details are sent.

## Crash reports

Crash reports are **off by default**. If you turn them on in Settings, Firebase Crashlytics receives
the details of a crash, or of an error the app recovered from (for example a save or a sync that
failed), with your device model and Android version, so bugs can be fixed. A report says which part
of the app failed and where; it does not include the error's own text, and it contains no health
records. You can turn them off again at any time.

## What VitalFlow does not do

- No advertising and no advertising IDs.
- No selling or renting of your data.
- No analytics or tracking libraries.
- No access to your contact list, photos you did not choose, or other apps' data.
- No location tracking: location is read only when you tap "Text … my location" on the emergency
  card.

## Keeping and deleting your data

- **Log out** backs up your data to your account and keeps it on the phone, so logging in again
  carries on where you left off. If a different account signs in on the same phone, the app asks
  first and then removes the earlier account's data from the phone (it stays in that account's
  backup); two accounts' data are never mixed.
- **Export My Data** gives you a copy of your records as an Excel file.
- **Settings > Family**, then a person, then **Remove** deletes that person and everything logged for
  them from the phone and your backup. This cannot be undone.
- **Settings > Privacy & account > Delete account** deletes your cloud backup, your sign-in and
  everything VitalFlow stores on the phone, straight away. You confirm with your password or Google
  account first. This cannot be undone.
- If you can no longer sign in, email arpithk3@gmail.com from the address you signed up with, and your
  account and backup are deleted within 30 days. Uninstalling the app erases everything stored on the
  phone.

## Security

Data travels to Google's services over encrypted connections (TLS). Your Gemini API key is encrypted
with a key held in the Android Keystore. You can also lock the app with your fingerprint or screen
lock in Settings.

## Children

VitalFlow is not intended for children under 13 to use, and does not knowingly collect data from
them. A parent or carer may record a child's medicines and readings on their own phone as someone
they look after; that data stays under the parent's account, is never sent to the AI, and is
deleted when the parent removes that person or deletes their account. If you believe a child has
used VitalFlow themselves, contact us and the data will be deleted.

## Changes to this policy

If this policy changes, the new version is published here with a new effective date. Significant
changes are also announced in the app.

## Contact

Questions or requests about your data: **arpithk3@gmail.com**
