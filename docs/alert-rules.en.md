# MANTA alert rules (summary)

[한국어 (full version)](alert-rules.md)

> **Draft, 2026-12-23.** A short summary of the Korean document. Rules and levels may change after review and pilot testing.

MANTA **measures the phone's movement for 1 s, vibrates and lights the screen, and rings once, only if nobody reacts within 5 s.** It no longer guesses where the phone is.

Until 2026-12-22 a CNN judged whether the phone was in the hand, on a desk, or in a pocket or bag. No sensor we tried settles that reliably: the CNN got only about half of the hands held in the dark right, ultrasound did not clearly help, vibration echo on an empty can on a desk looked like a bed, and the proximity sensor did not react to cloth. The CNN and the older threshold rules remain in `MANTA_Analysis` for comparison.

| Phone | Vibration and screen | Sound |
|---|---|---|
| In use (screen on and unlocked) | - | - (the other app's banner only) |
| Anything else | After 1 s of measuring, 100% and the screen on | Once, only without a reaction within 5 s |

- **Reaction:** the power button turns the screen off, the phone is unlocked, the notifications sharing the alert are all dismissed, or the phone moves differently than in the second before the vibration: it turns by more than 30°, suddenly moves much more, or stops after walking. Android does not report touches on the lock screen, so a touch counts only if it moves the phone. Reactions after the sound are not tracked.
- **One sound.** The phone cannot tell unheard from ignored, so it rings once.
- **False reactions** cancel the sound. In recordings without any alert they came to 0–8% of simulated alerts, depending on the place (Korean document, section 5). On 2026-12-23 the rules caught all 20 vibrations after which P1 moved the phone. That is one person, waiting for the vibration, so real use may be worse. Reactions with the phone in a bag or coat are not measured.
- **Sound level:** always as loud as the phone's notification volume at 70% of its steps, whatever the user has set. Silent and vibrate modes, do not disturb and a notification volume of 0 keep it quiet. A sound comes only after a missed vibration, and lowering it by light would be guessing the place again. The app uses only the accelerometer, and only from 1 s before the vibration until a reaction or the sound.

## Decision order

![MANTA notification decision tree](images/decision-tree-en.svg)

1. **App left to MANTA?** If not, use the phone's own settings for that app.
2. **Silent notification** (ongoing status, call, etc.)? MANTA stays silent.
3. **Burst?** If the chat is muted or this is its 5th notification within 10 s, no alert; only that chat is muted for 1 minute.
4. **Phone in use?** Banner only.
5. **Limits:** drop the methods the user turned off for the app, and apply the phone's silent, vibrate and Do Not Disturb modes. The calendar is not used: how much an event matters differs by event and by person.
6. Measure movement for 1 s, **vibrate** and light the screen, wait 5 s for a reaction, then **ring** once without one.

The first screen counts real alerts answered before the sound and those that rang. Only the counts are stored.

## Known limits

Someone holding the phone with its screen off gets a sound unless they turn it on. In a bed or bag the alert is effectively 3 s late. The sound does not rise with the noise around. The screen also lights up in a pocket or a dark room. Checked on one phone only, without a user study.
