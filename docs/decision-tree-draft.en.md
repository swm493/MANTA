# [Draft] MANTA notification decision tree

[한국어](decision-tree-draft.ko.md)

> **Draft (2026-12-16).** This follows the [MANTA notification flowchart in Figma](https://www.figma.com/design/3huNN2fctRpW9n1j2JFgmu/). Parts of it are not in `app` yet, and logic, thresholds and wording may change after review and pilot testing. Alert levels, sensor thresholds and differences from the current app are in the [situation alert draft](situation-alert-draft.md) (Korean).

![MANTA notification decision tree](images/decision-tree-en.png)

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
Sense for 4.3 seconds. Is the phone on the person?
- **On person:** go to step 6a.
- **Off person:** go to step 6b.
- **Uncertain:** do not alert yet. Keep sensing and go to step 6a or 6b once the answer is certain. If it is still uncertain after 30 more seconds, wake the screen with medium vibration and a soft sound, and go to step 7. The limit keeps the notification from being lost.

## Step 6: Surroundings (not implemented)

For now, the app only reports that the phone is outside a pocket or bag when the light is above 5 lx. This does not change the alert. In the dark the answer is unknown, and the ultrasound check is meant for that case.

**6a. On person: ultrasound check.** Is the phone inside a pocket or bag?
- **Yes:** medium vibration + soft sound, because vibration can go unnoticed in some pockets and bags.
- **No** (in hand): medium vibration.
- **Ultrasound unavailable** (proposal): skip the check when no sound would be played anyway. Otherwise use light instead: medium vibration when it is bright, medium vibration + soft sound when it is dark.

**6b. Off person.** Check light, noise, whether the phone is enclosed, and whether the screen faces up or down. How each result maps to an alert is undecided. The current proposal is to wake the screen and play a soft sound.

## Step 7: Calendar
Is the calendar option on and an event in progress?
- **Yes:** no sound, and light vibration at most.
- **No:** go to step 8 unchanged.

## Step 8: Methods turned off and phone modes
For apps left to MANTA, drop any method the user turned off: waking the screen, vibration or sound. Then apply the phone's silent, vibrate and Do Not Disturb modes and deliver the alert. The phone modes also apply to apps not left to MANTA.

## Earlier proposals not in the flowchart
These were in the previous version of this document but are not in the flowchart. They may help when deciding the alerts for step 6b.
- **Face up on a table:** wake screen + short vibration. Add a soft sound if the room is moderate or loud.
- **Face down:** vibration. Add sound if the room is loud.
- **Bag being carried:** sound scaled to room noise.
- **Bag on the floor, drawer:** one soft chime, or a moderate sound for important alerts.
- **Escalation:** if an important alert isn't acknowledged within about 30 s, step it up one level, never above the calendar cap.

## Open issues
- Measurements must show whether ultrasound can tell when the phone is inside a pocket or bag.
- The banner rule in step 4 needs confirming, and the alerts for step 6b need deciding.
- Current recordings don't include bag or drawer cases. More sessions are needed to set the step 6 thresholds.
