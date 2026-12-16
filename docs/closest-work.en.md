# Closest work to MANTA

[한국어](closest-work.ko.md) · Full survey: [related-work.en.md](related-work.en.md)

> Written 2026-12-16. These are the studies and products that overlap most with MANTA, ranked by how close they are. Use this to know what to cite, what not to claim as new, and how to explain the difference.

**Bottom line:** none of these is a copy of MANTA, but the top two papers already did the echo idea and the "adapt the alert to placement" idea. MANTA's value is in combining them into one per-notification decision.

## Ranked by overlap

| # | Work | Type | What it does | Overlap with MANTA | Key difference |
| --- | --- | --- | --- | --- | --- |
| 1 | Diaconita et al. [Do you hear what I hear? Using acoustic probing to detect smartphone locations](https://www.kom.tu-darmstadt.de/publications/DRE+14-1). IEEE PerCom Workshops 2014 | Paper | Plays short sounds through the speaker, records the echo, classifies backpack, desk (up/down), hand, pocket at up to 99% | **Very high.** Same technique as MANTA's ultrasound pocket/bag check | Stops at classification; MANTA uses near-ultrasound and turns the result into an alert choice |
| 2 | Diaconita et al. [Bleep bleep! Determining smartphone locations by opportunistically recording notification sounds](https://doi.org/10.4108/icst.mobiquitous.2014.258035). MobiQuitous 2014 | Paper | Hears how muffled its own ringtone is to infer pocket, bag or table (over 94%), then adjusts ringtone volume | **Very high.** Same goal: adapt the alert to where the phone is | Only learns after a ring has played and only changes volume; MANTA decides before alerting and switches between vibration, sound and banner |
| 3 | Google Pixel [Adaptive Vibration](https://support.google.com/pixelphone/answer/2819577?hl=en) (Pixel 7 and later) | Product | Uses the mic and other sensors to adjust vibration strength for calls, notifications and alerts | **High.** Shipped, sensor-driven alert adaptation | Vibration strength only; method undisclosed; no sound/banner choice, no burst handling |
| 4 | Google Pixel 6a adaptive alert vibration ([same page](https://support.google.com/pixelphone/answer/2819577?hl=en)) | Product | Weakens alert vibration when the phone is still and face up | **High** for the not-carried branch | Single rule (still + face up); MANTA's branch also checks light, volume and face down |
| 5 | Wiese, Saponas, Brush. [Phoneprioception: enabling mobile phones to infer where they are kept](https://doi.org/10.1145/2470654.2481296). CHI 2013 | Paper | Accelerometer infers in pocket/bag vs. out and on-body vs. not, about 85% | **High** for the "is someone carrying it" step | Placement only, no alerting; MANTA adds an echo check to get past IMU's ~85% |
| 6 | Android [Notification cooldown](https://support.google.com/android/answer/9079661) | Product | Lowers sound and pop-ups when many notifications arrive in a short time | **Medium-high.** Same idea as MANTA's burst limiter | Device-wide; MANTA limits per chat room (5 in 10 s → hold that room 1 min) |
| 7 | Samsung [Increase volume in pocket](https://www.samsung.com/in/support/mobile-devices/how-to-increase-the-samsung-galaxy-s3-ringtone-volume-when-it-is-in-pocket-or-a-bag) (Galaxy S3 era) | Product | Raises ringtone volume for calls when the phone is in a pocket or bag | **Medium.** Placement → louder sound, the same call as the "pocket gets sound" rule | Calls only, volume only |
| 8 | Apple [Attention Aware features](https://support.apple.com/102216) (iPhone X and later) | Product | Lowers alert volume when the TrueDepth camera sees the user looking | **Medium.** Same logic as "screen on and unlocked → banner only" | Uses gaze, not screen state; volume only |
| 9 | Exler et al. [Investigating the perceptibility of different notification types on smartphones depending on the smartphone position](https://doi.org/10.1145/3123024.3124560). UbiComp/ISWC 2017 Adjunct | Paper | Measures how noticeable different notification types are depending on phone position | **Medium.** The study behind MANTA's premise | A user study, not a system; good evidence for the jeans-pocket debate |

## What not to claim as new

- **Detecting pocket or bag with an echo.** Diaconita 2014 did it; cite them.
- **Changing the alert based on where the phone is.** Bleep bleep, Pixel Adaptive Vibration and Samsung already do versions of this.
- **Calming notification bursts.** Android Notification cooldown does it device-wide.

## What MANTA can claim

To our knowledge, no single paper or product does all of this together:
- picks vibration, sound or a banner for **every** notification, before it alerts
- fuses motion, screen state, orientation and an echo check
- limits bursts **per chat room**
- **never drops** a message
- uses readable rules instead of an undisclosed model

Slide one-liner:

> MANTA combines on-body sensing with an ultrasound echo check to choose, for every notification, whether to vibrate, ring or just show a banner.

Avoid "first". If needed, say "to our knowledge, no existing system combines these".

## What would make the claim convincing

- **A small comparison test:** MANTA vs. default Android or a fixed-settings phone, measuring missed alerts and how annoying people found them.
- **The echo probe on a real phone in a real pocket:** it is still untested, and EchoTag ([MobiCom 2015](https://doi.org/10.1145/2789168.2790102)) saw echo accuracy in a home drop sharply after a week.
