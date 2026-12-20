# [Draft] MANTA notification decision tree

[한국어](decision-tree-draft.ko.md)

> **Draft (2026-12-20).** This follows the [MANTA notification flowchart in Figma](https://www.figma.com/design/3huNN2fctRpW9n1j2JFgmu/), updated on 2026-12-20. Parts of it are not in `app` yet, and logic, thresholds and wording may change after review and pilot testing. Alert levels, sensor thresholds and differences from the current app are in the [situation alert draft](situation-alert-draft.md) (Korean).

![MANTA notification decision tree](images/decision-tree-en.svg)

Dashed shapes are not in the app yet or not confirmed. When another app's notification arrives, it goes through these checks in order.

## Step 1: Apps left to MANTA
Did the user leave this app to MANTA? Every app is left to MANTA at first.
- **Yes:** go to step 2.
- **No:** play the sound and vibration set for the app on the phone. Skip steps 2 to 7 and go to step 8.

## Step 2: Silent notifications
Is this a notification MANTA never alerts for, such as an ongoing status or a call?
- **Yes:** MANTA stays silent.
- **No:** go to step 3.

## Step 3: Bursts
Is this chat already muted, or is this its 5th notification within 10 seconds?
- **Yes:** no alert. Only that chat is muted, for 1 minute. Other chats alert as usual.
- **No:** go to step 4.

## Step 4: Screen (to be confirmed)
Is the screen on and unlocked?
- **Yes:** show only the banner, since the user is using the phone, and go to step 7.
- **No:** go to step 5.

## Step 5: Motion
Sense for 4.3 seconds. Is the phone on the person? A CNN is the main method for this decision, but it is not in the app yet. The current threshold rules stay as the legacy baseline for comparison.
- **On or off person:** go to step 6.
- **Uncertain:** do not alert yet. Keep sensing and go to step 6 once the answer is certain. If it is still uncertain after 30 more seconds, wake the screen with medium vibration and a soft sound, and go to step 7. The limit keeps the notification from being lost.

## Step 6: Screen, vibration and sound (partly implemented)

Each is decided on its own.

- **Screen:** wake it when the surroundings are dark and the phone is not inside a pocket or bag.
- **Vibration:** on the person, it follows motion: light when still, strong when walking. Off the person, it follows room noise: light when quiet, strong when loud.
- **Sound:** none on the person. Off the person, it follows room noise.

Two parts are missing from the current app.

- **Inside or outside:** the app cannot tell them apart in the dark. It wakes the screen at 5 lx or less when the phone is off the person, and never when it is on the person. The plan is for the CNN from step 5 to decide this from light, motion and ultrasound together.
- **Room noise:** the app does not use the microphone, so off the person it always uses medium vibration and a soft sound.

## Step 7: Calendar
Is the calendar option on and an event in progress?
- **Yes:** no sound, and light vibration at most.
- **No:** go to step 8 unchanged.

## Step 8: Methods turned off and phone modes
For apps left to MANTA, drop any method the user turned off: waking the screen, vibration or sound. Then apply the phone's silent, vibrate and Do Not Disturb modes and deliver the alert. The phone modes also apply to apps not left to MANTA.

## Earlier proposals not in the flowchart
These were in the previous version of this document but are not in the flowchart. They are kept for reference.
- **Face up on a table:** wake screen + short vibration. Add a soft sound if the room is moderate or loud.
- **Face down:** vibration. Add sound if the room is loud.
- **Bag being carried:** sound scaled to room noise.
- **Bag on the floor, drawer:** one soft chime, or a moderate sound for important alerts.
- **Escalation:** if an important alert isn't acknowledged within about 30 s, step it up one level, never above the calendar cap.

## Open issues
- The CNN must be trained and its performance compared with the legacy rules.
- Measurements must show whether ultrasound helps tell when the phone is inside a pocket or bag.
- The banner rule in step 4 needs confirming, and the room noise thresholds need deciding.
- Current recordings don't include bag or drawer cases. More sessions are needed to set the step 6 thresholds.
