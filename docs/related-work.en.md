# MANTA related work

[한국어](related-work.ko.md) · See also: [closest-work.en.md](closest-work.en.md)

> Compiled 2026-12-16. Every paper was checked against a DOI registry, the publisher or an author page. Product features are cited from the vendor's own support page unless marked otherwise.

MANTA picks vibration, sound or a visual alert for each incoming notification from where the phone is and what the user is doing. Prior work covers each piece separately (placement sensing, acoustic probing, interruptibility, batching), and phone makers ship narrow single-signal versions. We found no work that combines on-body sensing, an active ultrasound check and per-chat burst limiting into one modality decision.

## 1. Phone placement and on-body detection

Placement inference from a phone's own sensors is established, at roughly 80–85% accuracy from passive sensing alone. MANTA only needs a coarse answer (carried, not carried, uncertain) to pick a modality.

| Work | What it does | Relation to MANTA |
| --- | --- | --- |
| Wiese, Saponas, Brush. [Phoneprioception: enabling mobile phones to infer where they are kept](https://doi.org/10.1145/2470654.2481296). CHI 2013, pp. 2157–2166 | Accelerometer data from 32 people over two weeks infers enclosed (pocket, bag) vs. not, and on-body vs. not, at about 85% each | Closest match to MANTA's "is someone carrying it" step. MANTA adds an active ultrasound check because IMU alone tops out around 85% |
| Miluzzo, Papandrea, Lane, Lu, Campbell. [Pocket, Bag, Hand, etc.: automatically detecting phone context through discovery](https://www.cs.dartmouth.edu/~campbell/papers/miluzzo-phonesense.pdf). PhoneSense workshop 2010 | Microphone tells in-pocket from out-of-pocket, about 80% (preliminary) | Early proof that placement can be sensed on the phone; passive audio only, no modality choice |
| Exler, Dinse, Günes, Hammoud, Mattes, Beigl. [Investigating the perceptibility of different notification types on smartphones depending on the smartphone position](https://doi.org/10.1145/3123024.3124560). UbiComp/ISWC 2017 Adjunct, pp. 970–976 | Studies how noticeable different notification types are depending on where the phone is | Empirical basis for MANTA's core claim that the best modality depends on placement; relevant to the jeans-pocket sound debate |

## 2. Acoustic and ultrasound sensing of surroundings

Active acoustic probing (play a sound, listen to the echo) reaches 97–99% placement accuracy in lab studies, far above passive sensing. Diaconita et al. 2014 is the nearest neighbour to MANTA's ultrasound step.

| Work | What it does | Relation to MANTA |
| --- | --- | --- |
| Diaconita, Reinhardt, Englert, Christin, Steinmetz. [Do you hear what I hear? Using acoustic probing to detect smartphone locations](https://www.kom.tu-darmstadt.de/publications/DRE+14-1). IEEE PerCom Workshops 2014 | Speaker plays short pilot sounds, mic records the reflection; classifies backpack, desk (up/down), hand, pocket at up to 99% vs. 77% from ambient sound alone | Almost the same idea as MANTA's echo probe. MANTA uses near-ultrasound and feeds the result into a modality choice instead of stopping at classification |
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
| Pielot, Cardoso, Katevas, Serrà, Matic, Oliver. [Beyond interruptibility: predicting opportune moments to engage mobile phone users](https://doi.org/10.1145/3130956). IMWUT 1(3), 2017 | ML on usage and sensor data predicts when users will engage | Predicts engagement, not the alert channel; MANTA's rules are transparent |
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
| Google Pixel [Adaptive Vibration](https://support.google.com/pixelphone/answer/2819577?hl=en) (Pixel 7+) | "Uses your phone's microphone and other sensors" to adjust vibration strength | Closest shipped product; changes vibration strength only, while MANTA switches vibration / sound / banner |
| Google Pixel 6a adaptive alert vibration ([same page](https://support.google.com/pixelphone/answer/2819577?hl=en)) | Lowers alert vibration when the phone is still and face up | Matches MANTA's face-up/down check in the not-carried branch |
| Google Pixel [Flip to Shhh](https://support.google.com/pixelphone/answer/12206413?hl=en) (Pixel 4a+) | Silences calls when the phone is placed face down | Manual gesture; MANTA reads orientation automatically |
| Android [Notification cooldown](https://support.google.com/android/answer/9079661) | Reduces sound and pop-ups when many notifications arrive quickly | Same idea as MANTA's burst limit, but device-wide; MANTA limits per chat room |
| Apple [Attention Aware features](https://support.apple.com/102216) (iPhone X+) | TrueDepth camera detects the user looking and lowers alert volume | Same logic as "screen on → banner only", using gaze |
| Apple iOS Scheduled Summary ([MacRumors guide](https://www.macrumors.com/how-to/use-notification-summary), iOS 15+) | Bundles non-urgent notifications and delivers them at set times | Scheduled batching; MANTA batches only bursts |
| Samsung Galaxy [Increase volume in pocket](https://www.samsung.com/in/support/mobile-devices/how-to-increase-the-samsung-galaxy-s3-ringtone-volume-when-it-is-in-pocket-or-a-bag) (Galaxy S3 era) | Raises ringtone volume for calls when the phone is in a pocket or bag | Industry precedent for the jeans-pocket debate: louder sound in pockets, calls only |
