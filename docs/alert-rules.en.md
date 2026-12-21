# MANTA alert rules (summary)

[한국어 (full version)](alert-rules.md)

> **Draft, tidied 2026-12-21.** A short summary of the Korean document. Rules, levels and thresholds may change after review and pilot testing.

## Status

- Picks the screen, vibration and sound separately for each notification from another app.
- A CNN judges where the phone is and decides the alert in `app` (2026-12-21). It reads the last second of linear acceleration and rotation plus the light level and how far the screen faces up or down, and must be at least 80% sure. The legacy threshold rules are not in `app`; they are kept in `MANTA_Analysis/manta_compare.py` to compare performance.
- The CNN was compared with the legacy rules on a PC. On sessions of P1 and P2 left out of training, the setup used in `app` alerted correctly about 87% of the time (2026-12-21). It is an interim result from too few sessions; the comparison numbers are in the "CNN 비교 결과" sheet of `측정_데이터_목록.xlsx`.

## Outcomes and alerts

**Carried** means touching the skin, i.e. held in the hand. A pocket or bag counts as away inside, since vibration may not be felt there. Mixing up carried and away inside in the dark means no sound when one is needed; this is the most important distinction.

| Outcome | Examples | Screen | Vibration | Sound | In `app` |
|---|---|---|---|---|---|
| Looking at the phone | Screen on and unlocked | Banner | - | - | Yes, to be confirmed |
| Carried | Held in the hand, still or walking | Wake when dark | 30-100%, stronger with more motion | - | Yes |
| Away, outside | Desk, stand, face down | Wake when dark | 30-100%, stronger in louder rooms | 5-40%, louder in louder rooms | Yes |
| Away, inside | Pocket, bag (worn or put down), hung coat | - | 100%, not relied on | 70%, louder than away outside, 3 s after the vibration starts unless the screen is on by then | Yes |
| Still uncertain after 30 s | The CNN stays below 80% sure, or too few samples | Wake | 60% | 30% | Yes |

Away inside vibrates first and rings 3 s later only if the screen is still off (2026-12-21), because a hand in the dark is easily taken for a pocket. It rings at once if the screen was already on or vibration is not available.

Levels are continuous, not steps (2026-12-21). Vibration is a share of the strongest amplitude, and sound a share of the user's notification volume. Motion runs from 0.5 to 3.5 m/s² RMS and room noise from -65 to -40 dBFS; the noisy end is a guess, and both need more recordings. Without a noise reading, away outside uses the middle: 65% vibration and 23% sound. Only the loudness is used; nothing is recorded to storage. Android blocks the microphone for apps that are not on screen, so MANTA keeps a permanent notification while notification access and the microphone are allowed. Open the app once after a reboot or an update.

## Decision order

![MANTA notification decision tree](images/decision-tree-en.svg)

The same chart is in [Figma](https://www.figma.com/design/3huNN2fctRpW9n1j2JFgmu/). Dashed shapes are not in the app yet or not confirmed.

1. **App left to MANTA?** If not, use the phone's own settings for that app and go to step 8.
2. **Silent notification** (ongoing status, call, etc.)? MANTA stays silent.
3. **Burst?** If the chat is muted or this is its 5th notification within 10 s, no alert; only that chat is muted for 1 minute.
4. **Screen on and unlocked?** Banner only, then step 7 (to be confirmed).
5. **Situation:** sense for 1.5 s. If uncertain, keep sensing; after 30 more seconds, wake the screen with 60% vibration and 30% sound.
6. **Alert** per the table above.
7. **Calendar event in progress** (option on)? No sound, 30% vibration at most.
8. Drop methods the user turned off for the app, then apply the phone's silent, vibrate and Do Not Disturb modes.

Ultrasound echo sensing is an experiment in `collector`. It did not clearly help in the comparison (83% with, 82% without), so `app` does not use it.
