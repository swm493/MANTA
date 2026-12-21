# MANTA related work

[한국어](related-work.ko.md)

> Compiled 2026-12-16, tidied 2026-12-21 (closest work merged in as section 6, MANTA's side updated to the current design). Every paper was checked against a DOI registry, the publisher or an author page. Product features are cited from the vendor's own support page unless marked otherwise.

MANTA sets the screen, vibration and sound separately for each incoming notification from where the phone is: in the hand, left out, or inside a pocket or bag. Prior work covers each piece separately (placement sensing, acoustic probing, interruptibility, batching), and phone makers ship narrow single-signal versions. We found no work that combines phone placement sensing and per-chat burst limiting into one modality decision.

## 1. Phone placement and on-body detection

Placement inference from a phone's own sensors is established, at roughly 80–85% accuracy from passive sensing alone. MANTA only needs a coarse answer (carried, away outside, away inside, uncertain) to pick a modality.

| Work | What it does | Relation to MANTA |
| --- | --- | --- |
| Wiese, Saponas, Brush. [Phoneprioception: enabling mobile phones to infer where they are kept](https://doi.org/10.1145/2470654.2481296). CHI 2013, pp. 2157–2166 | Accelerometer data from 32 people over two weeks infers enclosed (pocket, bag) vs. not, and on-body vs. not, at about 85% each | Closest match to MANTA's carried decision. IMU alone tops out around 85%, so MANTA also uses light and is testing whether an active ultrasound check helps (unproven) |
| Miluzzo, Papandrea, Lane, Lu, Campbell. [Pocket, Bag, Hand, etc.: automatically detecting phone context through discovery](https://www.cs.dartmouth.edu/~campbell/papers/miluzzo-phonesense.pdf). PhoneSense workshop 2010 | Microphone tells in-pocket from out-of-pocket, about 80% (preliminary) | Early proof that placement can be sensed on the phone; passive audio only, no modality choice |
| Exler, Dinse, Günes, Hammoud, Mattes, Beigl. [Investigating the perceptibility of different notification types on smartphones depending on the smartphone position](https://doi.org/10.1145/3123024.3124560). UbiComp/ISWC 2017 Adjunct, pp. 970–976 | Studies how noticeable different notification types are depending on where the phone is | Empirical basis for MANTA's core claim that the best modality depends on placement; relevant to the jeans-pocket sound debate |

## 2. Acoustic and ultrasound sensing of surroundings

Active acoustic probing (play a sound, listen to the echo) reaches 97–99% placement accuracy in lab studies, far above passive sensing. Diaconita et al. 2014 is the nearest neighbour to MANTA's ultrasound experiment.

| Work | What it does | Relation to MANTA |
| --- | --- | --- |
| Diaconita, Reinhardt, Englert, Christin, Steinmetz. [Do you hear what I hear? Using acoustic probing to detect smartphone locations](https://www.kom.tu-darmstadt.de/publications/DRE+14-1). IEEE PerCom Workshops 2014 | Speaker plays short pilot sounds, mic records the reflection; classifies backpack, desk (up/down), hand, pocket at up to 99% vs. 77% from ambient sound alone | Almost the same idea as the echo probe MANTA is experimenting with. MANTA tests near-ultrasound and, if it proves useful, will feed the result into a modality choice instead of stopping at classification |
| Diaconita, Reinhardt, Christin, Rensing. [Bleep bleep! Determining smartphone locations by opportunistically recording notification sounds](https://doi.org/10.4108/icst.mobiquitous.2014.258035). MobiQuitous 2014 | Records how the phone's own ringtone is muffled to infer pocket, bag or table (over 94% precision) and adjust ringtone volume | Same goal of adapting alerts to placement, but it learns only after a sound has played. MANTA decides before alerting |
| Tung, Shin. [EchoTag: accurate infrastructure-free indoor location tagging with smartphones](https://doi.org/10.1145/2789168.2790102). MobiCom 2015 | 11–22 kHz chirps and their echoes recognise trained spots at about 98% (1 cm resolution) | Shows echo sensing works on stock speakers and mics; accuracy in a home dropped sharply after a week, a risk for MANTA's untested probe |
| Azizyan, Constandache, Choudhury. [SurroundSense: mobile phone localization via ambience fingerprinting](https://doi.org/10.1145/1614320.1614350). MobiCom 2009, pp. 261–272 | Fingerprints a place from ambient sound, light, colour and motion | Classic multi-sensor ambience work; passive and place-level, while MANTA is active and phone-surroundings-level |

## 3. Interruptibility and context-aware notifications

This line of work mostly asks *when* to interrupt. MANTA asks *how*: it always delivers and changes the channel instead of the timing.

| Work | What it does | Relation to MANTA |
| --- | --- | --- |
| Ho, Intille. [Using context-aware computing to reduce the perceived burden of interruptions from mobile devices](https://doi.org/10.1145/1054972.1055100). CHI 2005 | On-body accelerometers time interruptions at activity transitions; users find them less burdensome | Early proof that motion sensing improves interruptions. MANTA uses motion to pick a channel rather than delay |
| Fischer, Greenhalgh, Benford. [Investigating episodes of mobile phone activity as indicators of opportune moments to deliver notifications](https://doi.org/10.1145/2037373.2037402). MobileHCI 2011, pp. 181–190 | Notifications right after a call or SMS get faster responses | Supports the "screen on and unlocked → banner only" branch |
| Pielot, Church, de Oliveira. [An in-situ study of mobile phone notifications](https://doi.org/10.1145/2628363.2628364). MobileHCI 2014, pp. 233–242 | Logs real notification load and response times for a week; messaging dominates and users feel pressure to reply fast | Motivates MANTA's focus on chat apps and the per-room burst limit |
| Mehrotra, Pejovic, Vermeulen, Hendley, Musolesi. [My phone and me: understanding people's receptivity to mobile notifications](https://doi.org/10.1145/2858036.2858566). CHI 2016, pp. 1021–1032 | Receptivity depends on content, sender and current task; builds predictors for it | Content-aware; MANTA is content-blind and context-only, which is simpler and more private |
| Pielot, Cardoso, Katevas, Serrà, Matic, Oliver. [Beyond interruptibility: predicting opportune moments to engage mobile phone users](https://doi.org/10.1145/3130956). IMWUT 1(3), 2017 | ML on usage and sensor data predicts when users will engage | Predicts engagement, not the alert channel; MANTA sets the channel, and decisions outside situation sensing are readable rules |
| Mehrotra, Musolesi. [Intelligent notification systems: a survey of the state of the art and research challenges](https://arxiv.org/abs/1711.10171). arXiv 2018 | Survey covering audio, visual and haptic channels, ringer-mode habits and deferral | One citation for the whole field; most systems it reviews change timing, not channel |

## 4. Notification batching and deferral

Batching and deferral improve well-being and reduce cognitive load, but switching notifications off entirely backfires. That supports throttling bursts per chat room instead of muting.

| Work | What it does | Relation to MANTA |
| --- | --- | --- |
| Fitz, Kushlev, Jagannathan, Lewis, Paliwal, Ariely. [Batching smartphone notifications can improve well-being](https://doi.org/10.1016/j.chb.2019.07.016). Computers in Human Behavior 101, 2019, pp. 84–94 | Field experiment (n = 237): batching 3×/day improved attention, productivity and mood; no notifications raised anxiety and FoMO | Backs the burst limiter (5 in 10 s → hold that room 1 min) as a light batch, and argues against blanket silencing |
| Okoshi, Ramos, Nozaki, Nakazawa, Dey, Tokuda. [Attelia: reducing user's cognitive load due to interruptive notifications on smart phones](https://ieeexplore.ieee.org/document/7146515). IEEE PerCom 2015, pp. 96–104 | Defers notifications to breakpoints in phone use; cognitive load −46% (lab), −33% (16-day field study) | Deferral by timing; MANTA defers only bursts and otherwise adapts the channel |
| Pielot, Rello. [Productive, anxious, lonely: 24 hours without push notifications](https://doi.org/10.1145/3098279.3098526) ([arXiv](https://arxiv.org/abs/1612.02314)). MobileHCI 2017 | A day with all notifications off made people more focused but more anxious | Supports "always deliver, just less intrusively" |

## 5. Similar products

Phone makers ship one or two of MANTA's signals as separate toggles. None combine them into one per-notification decision, and none publish how they sense.

| Product feature | What it does | Relation to MANTA |
| --- | --- | --- |
| Google Pixel [Adaptive Vibration](https://support.google.com/pixelphone/answer/2819577?hl=en) (Pixel 7+) | "Uses your phone's microphone and other sensors" to adjust vibration strength | Closest shipped product; changes vibration strength only, while MANTA sets the screen, vibration and sound separately |
| Google Pixel 6a adaptive alert vibration ([same page](https://support.google.com/pixelphone/answer/2819577?hl=en)) | Lowers alert vibration when the phone is still and face up | Similar to adjusting vibration when away outside; MANTA uses the screen direction only to judge where the phone is |
| Google Pixel [Flip to Shhh](https://support.google.com/pixelphone/answer/12206413?hl=en) (Pixel 4a+) | Silences calls when the phone is placed face down | Manual gesture; MANTA treats a face-down phone as away outside like any other |
| Android [Notification cooldown](https://support.google.com/android/answer/9079661) | Reduces sound and pop-ups when many notifications arrive quickly | Same idea as MANTA's burst limit, but device-wide; MANTA limits per chat room |
| Apple [Attention Aware features](https://support.apple.com/102216) (iPhone X+) | TrueDepth camera detects the user looking and lowers alert volume | Same logic as "screen on → banner only", using gaze |
| Apple iOS Scheduled Summary ([MacRumors guide](https://www.macrumors.com/how-to/use-notification-summary), iOS 15+) | Bundles non-urgent notifications and delivers them at set times | Scheduled batching; MANTA batches only bursts |
| Samsung Galaxy [Increase volume in pocket](https://www.samsung.com/in/support/mobile-devices/how-to-increase-the-samsung-galaxy-s3-ringtone-volume-when-it-is-in-pocket-or-a-bag) (Galaxy S3 era) | Raises ringtone volume for calls when the phone is in a pocket or bag | Industry precedent for the jeans-pocket debate: louder sound in pockets, calls only |

## 6. Closest work

The studies and products that overlap most with MANTA, ranked by how close they are. Use this to know what to cite, what not to claim as new, and how to explain the difference.

**Bottom line:** none of these is a copy of MANTA, but the top two papers already did the echo idea and the "adapt the alert to placement" idea. MANTA's value is in combining them into one per-notification decision.

### Ranked by overlap

| # | Work | Type | What it does | Overlap with MANTA | Key difference |
| --- | --- | --- | --- | --- | --- |
| 1 | Diaconita et al. [Do you hear what I hear? Using acoustic probing to detect smartphone locations](https://www.kom.tu-darmstadt.de/publications/DRE+14-1). IEEE PerCom Workshops 2014 | Paper | Plays short sounds through the speaker, records the echo, classifies backpack, desk (up/down), hand, pocket at up to 99% | **Very high.** Same technique as the ultrasound pocket/bag check MANTA is experimenting with | Stops at classification; MANTA tests near-ultrasound and, if it proves useful, will turn the result into an alert choice |
| 2 | Diaconita et al. [Bleep bleep! Determining smartphone locations by opportunistically recording notification sounds](https://doi.org/10.4108/icst.mobiquitous.2014.258035). MobiQuitous 2014 | Paper | Hears how muffled its own ringtone is to infer pocket, bag or table (over 94%), then adjusts ringtone volume | **Very high.** Same goal: adapt the alert to where the phone is | Only learns after a ring has played and only changes volume; MANTA decides before alerting and sets the screen, vibration and sound separately |
| 3 | Google Pixel [Adaptive Vibration](https://support.google.com/pixelphone/answer/2819577?hl=en) (Pixel 7 and later) | Product | Uses the mic and other sensors to adjust vibration strength for calls, notifications and alerts | **High.** Shipped, sensor-driven alert adaptation | Vibration strength only; method undisclosed; no sound/banner choice, no burst handling |
| 4 | Google Pixel 6a adaptive alert vibration ([same page](https://support.google.com/pixelphone/answer/2819577?hl=en)) | Product | Weakens alert vibration when the phone is still and face up | **High** for the away-outside alert | Single rule (still + face up); MANTA also uses light and room noise |
| 5 | Wiese, Saponas, Brush. [Phoneprioception: enabling mobile phones to infer where they are kept](https://doi.org/10.1145/2470654.2481296). CHI 2013 | Paper | Accelerometer infers in pocket/bag vs. out and on-body vs. not, about 85% | **High** for the carried decision | Placement only, no alerting; to get past IMU's ~85%, MANTA also uses light and is testing an echo check |
| 6 | Android [Notification cooldown](https://support.google.com/android/answer/9079661) | Product | Lowers sound and pop-ups when many notifications arrive in a short time | **Medium-high.** Same idea as MANTA's burst limiter | Device-wide; MANTA limits per chat room (5 in 10 s → hold that room 1 min) |
| 7 | Samsung [Increase volume in pocket](https://www.samsung.com/in/support/mobile-devices/how-to-increase-the-samsung-galaxy-s3-ringtone-volume-when-it-is-in-pocket-or-a-bag) (Galaxy S3 era) | Product | Raises ringtone volume for calls when the phone is in a pocket or bag | **Medium.** Placement → louder sound, the same call as the "away inside rings loud" rule | Calls only, volume only |
| 8 | Apple [Attention Aware features](https://support.apple.com/102216) (iPhone X and later) | Product | Lowers alert volume when the TrueDepth camera sees the user looking | **Medium.** Same logic as "screen on and unlocked → banner only" | Uses gaze, not screen state; volume only |
| 9 | Exler et al. [Investigating the perceptibility of different notification types on smartphones depending on the smartphone position](https://doi.org/10.1145/3123024.3124560). UbiComp/ISWC 2017 Adjunct | Paper | Measures how noticeable different notification types are depending on phone position | **Medium.** The study behind MANTA's premise | A user study, not a system; good evidence for the jeans-pocket debate |

### What not to claim as new

- **Detecting pocket or bag with an echo.** Diaconita 2014 did it; cite them.
- **Changing the alert based on where the phone is.** Bleep bleep, Pixel Adaptive Vibration and Samsung already do versions of this.
- **Calming notification bursts.** Android Notification cooldown does it device-wide.

### What MANTA can claim

To our knowledge, no single paper or product does all of this together:
- sets the screen, vibration and sound for **every** notification, before it alerts
- fuses motion, light and screen state
- limits bursts **per chat room**
- **never drops** a message
- publishes its method, with readable rules for every decision outside situation sensing

Slide one-liner:

> MANTA judges whether the phone is in the hand, left out, or inside a pocket or bag, and sets the screen, vibration and sound for every notification.

Avoid "first". If needed, say "to our knowledge, no existing system combines these".

### What would make the claim convincing

- **A small comparison test:** MANTA vs. default Android or a fixed-settings phone, measuring missed alerts and how annoying people found them.
- **The echo probe on a real phone in a real pocket:** it is still untested, and EchoTag ([MobiCom 2015](https://doi.org/10.1145/2789168.2790102)) saw echo accuracy in a home drop sharply after a week.
