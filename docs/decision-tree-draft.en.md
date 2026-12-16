# [Draft] MANTA notification decision tree

[한국어](decision-tree-draft.ko.md)

> **Draft (2026-12-16).** This is a proposed design, not yet implemented in `app`. Logic, thresholds and wording may change after review and pilot testing.

![MANTA notification decision tree](images/decision-tree-en.png)

When a notification arrives, it goes through these checks in order.

## Step 1: Dedupe (toggle)
Has a notification from the same channel (for example the same KakaoTalk group chat) come through in the last minute?
- **Yes:** cancel the notification to prevent spam.
- **No:** go to step 2.

## Step 2: Screen
Is the screen on and unlocked?
- **Yes:** visual only, since the user is using the phone.
- **No:** go to step 3.

## Step 3: IMU placement
Where is the phone?
- **On person** (in hand, in a pocket): go to step 4.
- **Off person** (on a table, in a bag): go to step 5.

## Step 4: On person, echo check
Is the phone in thick material, such as a thick coat pocket?
- **Thick:** sound.
- **Thin** (tight pants pocket, in hand): vibration.

## Step 5: Off person
Three questions, then a lookup.

**5a. Open, face down or enclosed?** (light + echo + gravity)
- **Open:** light is above a threshold, or the echo shows no close surface.
- **Face down:** gravity on the z-axis is negative (raw accelerometer, not linear accel), it's dark, and the echo shows one hard surface.
- **Enclosed:** dark, with damped, close reflections (a bag or drawer).

**5b. Still or carried?** IMU variance over the window. Low, periodic motion while off person means a bag being carried.

**5c. Room noise.** Mic band energy sorts the room into quiet, moderate or loud, which sets the sound level.

| State | Action |
|---|---|
| Open, still (face up on a table) | Wake screen + short vibration. Add a soft sound if the room is moderate or loud. |
| Face down, still | Vibrate, since the table amplifies it. Add sound if the room is loud. |
| Enclosed, carried (bag while walking) | Sound scaled to room noise. |
| Enclosed, still (bag on the floor, drawer) | Important: moderate sound. Normal: one soft chime. |
| Signals disagree (e.g. bright light but enclosed echo) | Uncertain: user's fallback mode. |

## Step 6: Calendar cap
Every final decision is capped by the calendar, so an important meeting isn't interrupted.

## Escalation
If an important alert isn't acknowledged within about 30 s, step it up one level (visual, then vibration, then soft sound, then loud), never above the calendar cap. Sensors can't tell whether the user is next to the phone or across the room, and this covers that case without guessing.

## Open issues
- The echo probe hasn't been tested on a real phone yet. Step 5a should still work from light and gravity alone if echo turns out to be noisy.
- Current recordings don't include bag or drawer cases. A few more sessions are needed to set the step 5 thresholds.
