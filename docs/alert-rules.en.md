# MANTA alert rules (summary)

[한국어 (full version)](alert-rules.md)

> **Draft, 2026-12-23.** A short summary of the Korean document. Rules and levels may change after review and pilot testing.

MANTA **vibrates at once and rings once, growing louder for about 5 s, only if nobody reacts within 3 s.** It no longer guesses where the phone is.

Until 2026-12-22 a CNN judged whether the phone was in the hand, on a desk, or in a pocket or bag. No sensor we tried settles that reliably: the CNN got only about half of the hands held in the dark right, ultrasound did not clearly help, vibration echo on an empty can on a desk looked like a bed, and the proximity sensor did not react to cloth. The CNN and the older threshold rules remain in `MANTA_Analysis` for comparison.

| Phone | Vibration | Sound |
|---|---|---|
| In use (screen on and unlocked) | - | - (the other app's banner only) |
| Anything else | At once, 100% | Once, only without a reaction within 3 s |

- **Reaction:** the screen turns on, the phone is unlocked, or the notifications sharing the alert are all dismissed. If the screen was already on, only the last two count. MANTA never wakes the screen itself, since that would look like a reaction.
- **One sound.** The phone cannot tell unheard from ignored, so it rings once. A reaction stops it.
- **Sound level**, as a share of the user's notification volume. It grows to 70% from 5-40% by room noise (-65 to -40 dBFS) in the light, and stays at 70% at 5 lx or less, where cloth may cover the phone. Light and noise are measured after the vibration, which the microphone would otherwise hear. Nothing is recorded to storage.
- Android blocks the microphone for apps that are not on screen, so MANTA keeps a permanent notification while notification access and the microphone are allowed. Open the app once after a reboot or an update.

## Decision order

![MANTA notification decision tree](images/decision-tree-en.svg)

1. **App left to MANTA?** If not, use the phone's own settings for that app.
2. **Silent notification** (ongoing status, call, etc.)? MANTA stays silent.
3. **Burst?** If the chat is muted or this is its 5th notification within 10 s, no alert; only that chat is muted for 1 minute.
4. **Phone in use?** Banner only.
5. **Limits:** during a calendar event (option on) 30% vibration and no sound. Then drop the methods the user turned off for the app, and apply the phone's silent, vibrate and Do Not Disturb modes.
6. **Vibrate**, wait 3 s for a reaction, then **ring** once without one.

The first screen counts real alerts answered before the sound, after it, and not within 30 s. Only the counts are stored.

## Known limits

Someone holding the phone with its screen off gets a sound unless they turn it on. In a bed or bag the alert is effectively 3 s late. In a dark room it rings at 70% even in the open. Checked on one phone only, without a user study.
