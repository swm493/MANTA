# MANTA 관련 연구

[English](related-work.en.md)

> 2026-12-16 작성, 2026-12-21 정리(가장 가까운 연구를 6장으로 합치고 MANTA 설명을 현재 설계에 맞춤). 모든 논문은 DOI 레지스트리, 출판사 또는 저자 페이지에서 실제로 있는지 확인했다. 제품 기능은 따로 표시하지 않은 한 제조사 공식 지원 페이지를 근거로 했다.

MANTA는 휴대폰이 어디에 있는지(손에 쥠, 밖에 둠, 주머니나 가방 안)를 보고, 들어오는 알림마다 화면, 진동, 소리를 각각 정한다. 기존 연구는 이 요소들(위치 감지, 음향 탐지, 방해 가능성, 알림 묶기)을 각각 따로 다루고, 휴대폰 제조사는 신호 하나만 쓰는 좁은 기능을 내놓았다. 휴대폰 위치 판단과 대화방별 연속 알림 제한을 하나의 알림 방식 결정으로 합친 사례는 찾지 못했다.

## 1. 휴대폰 위치 및 몸에 지님 감지

휴대폰 자체 센서로 위치를 추정하는 연구는 이미 자리를 잡았고, 수동 감지만으로 약 80~85% 정확도를 낸다. MANTA는 알림 방식을 고르는 데 대략적인 답(지님, 떨어짐·밖, 떨어짐·안, 불확실)만 있으면 된다.

| 연구 | 내용 | MANTA와의 관계 |
| --- | --- | --- |
| Wiese, Saponas, Brush. [Phoneprioception: enabling mobile phones to infer where they are kept](https://doi.org/10.1145/2470654.2481296). CHI 2013, pp. 2157–2166 | 32명의 2주치 가속도계 데이터로 닫힌 곳(주머니, 가방) 여부와 몸에 지님 여부를 각각 약 85%로 추정 | MANTA의 지님 판단과 가장 비슷하다. IMU만으로는 약 85%가 한계라서 MANTA는 조도를 함께 보고, 능동 초음파 확인이 도움이 되는지 시험하고 있다(효과 미확인) |
| Miluzzo, Papandrea, Lane, Lu, Campbell. [Pocket, Bag, Hand, etc.: automatically detecting phone context through discovery](https://www.cs.dartmouth.edu/~campbell/papers/miluzzo-phonesense.pdf). PhoneSense 워크숍 2010 | 마이크로 주머니 안/밖을 약 80%로 구분(예비 결과) | 위치를 휴대폰에서 감지할 수 있다는 초기 증거. 수동 오디오만 쓰고 알림 방식은 고르지 않는다 |
| Exler, Dinse, Günes, Hammoud, Mattes, Beigl. [Investigating the perceptibility of different notification types on smartphones depending on the smartphone position](https://doi.org/10.1145/3123024.3124560). UbiComp/ISWC 2017 Adjunct, pp. 970–976 | 휴대폰 위치에 따라 알림 종류별로 얼마나 잘 알아차리는지 연구 | "가장 좋은 알림 방식은 위치에 따라 다르다"는 MANTA 핵심 주장의 실증 근거. 청바지 주머니 소리 논쟁에 인용할 만하다 |

## 2. 주변 환경의 음향·초음파 감지

능동 음향 탐지(소리를 내고 반사음을 듣기)는 실험실 연구에서 위치 정확도 97~99%로, 수동 감지보다 훨씬 높다. Diaconita 외 2014가 MANTA의 초음파 실험과 가장 가까운 연구다.

| 연구 | 내용 | MANTA와의 관계 |
| --- | --- | --- |
| Diaconita, Reinhardt, Englert, Christin, Steinmetz. [Do you hear what I hear? Using acoustic probing to detect smartphone locations](https://www.kom.tu-darmstadt.de/publications/DRE+14-1). IEEE PerCom Workshops 2014 | 스피커로 짧은 신호음을 내고 마이크로 반사음을 녹음해 백팩, 책상(앞/뒷면), 손, 주머니를 최대 99%로 분류(주변 소리만 쓰면 77%) | MANTA가 실험 중인 반사음 확인과 거의 같은 아이디어. MANTA는 가청 한계 근처 초음파를 시험하며, 쓸모가 확인되면 분류에서 멈추지 않고 결과를 알림 방식 선택에 바로 쓴다 |
| Diaconita, Reinhardt, Christin, Rensing. [Bleep bleep! Determining smartphone locations by opportunistically recording notification sounds](https://doi.org/10.4108/icst.mobiquitous.2014.258035). MobiQuitous 2014 | 휴대폰 벨소리가 얼마나 묻히는지 녹음해 주머니, 가방, 책상을 추정(정밀도 94% 이상)하고 벨소리 크기를 조절 | 위치에 맞춰 알림을 바꾼다는 목표가 같다. 다만 소리가 이미 울린 뒤에 알아내고, MANTA는 울리기 전에 정한다 |
| Tung, Shin. [EchoTag: accurate infrastructure-free indoor location tagging with smartphones](https://doi.org/10.1145/2789168.2790102). MobiCom 2015 | 11~22 kHz 처프와 반사음으로 학습한 위치를 약 98%(1 cm 해상도)로 인식 | 일반 스피커와 마이크로 반사음 감지가 된다는 근거. 다만 가정 환경에서는 일주일 뒤 정확도가 크게 떨어졌고, 이는 아직 시험하지 않은 MANTA 탐지의 위험 요소다 |
| Azizyan, Constandache, Choudhury. [SurroundSense: mobile phone localization via ambience fingerprinting](https://doi.org/10.1145/1614320.1614350). MobiCom 2009, pp. 261–272 | 주변 소리, 빛, 색, 움직임으로 장소의 지문을 만듦 | 다중 센서 환경 인식의 고전. 수동적이고 장소 단위이며, MANTA는 능동적이고 휴대폰 바로 주변 단위다 |

## 3. 방해 가능성과 상황 인식 알림

이 분야는 주로 *언제* 방해할지를 묻는다. MANTA는 *어떻게*를 묻는다. 알림은 항상 전달하고, 시점 대신 방식을 바꾼다.

| 연구 | 내용 | MANTA와의 관계 |
| --- | --- | --- |
| Ho, Intille. [Using context-aware computing to reduce the perceived burden of interruptions from mobile devices](https://doi.org/10.1145/1054972.1055100). CHI 2005 | 몸에 단 가속도계로 활동이 바뀌는 순간에 알림을 보내자 부담이 줄었다 | 움직임 감지가 알림을 개선한다는 초기 증거. MANTA는 움직임으로 지연이 아니라 방식을 고른다 |
| Fischer, Greenhalgh, Benford. [Investigating episodes of mobile phone activity as indicators of opportune moments to deliver notifications](https://doi.org/10.1145/2037373.2037402). MobileHCI 2011, pp. 181–190 | 통화나 문자 직후의 알림에 더 빨리 반응 | "화면이 켜져 있고 잠금이 풀려 있음 → 배너만" 분기를 뒷받침 |
| Pielot, Church, de Oliveira. [An in-situ study of mobile phone notifications](https://doi.org/10.1145/2628363.2628364). MobileHCI 2014, pp. 233–242 | 일주일간 실제 알림 양과 반응 시간을 기록. 메신저 알림이 대부분이고 빨리 답해야 한다는 압박을 느낌 | MANTA가 채팅 앱에 집중하고 대화방별 연속 알림 제한을 두는 동기 |
| Mehrotra, Pejovic, Vermeulen, Hendley, Musolesi. [My phone and me: understanding people's receptivity to mobile notifications](https://doi.org/10.1145/2858036.2858566). CHI 2016, pp. 1021–1032 | 수용성은 내용, 보낸 사람, 현재 작업에 따라 다르며 이를 예측하는 모델을 만듦 | 내용 기반. MANTA는 내용을 보지 않고 상황만 보므로 더 단순하고 개인정보 측면에서 유리하다 |
| Pielot, Cardoso, Katevas, Serrà, Matic, Oliver. [Beyond interruptibility: predicting opportune moments to engage mobile phone users](https://doi.org/10.1145/3130956). IMWUT 1(3), 2017 | 사용 기록과 센서 데이터로 사용자가 콘텐츠에 반응할 시점을 머신러닝으로 예측 | 알림 방식이 아니라 반응 시점을 예측. MANTA는 시점이 아니라 방식을 정하고, 상황 판단 밖의 결정은 읽을 수 있는 규칙으로 한다 |
| Mehrotra, Musolesi. [Intelligent notification systems: a survey of the state of the art and research challenges](https://arxiv.org/abs/1711.10171). arXiv 2018 | 소리, 화면, 촉각 알림 채널, 무음 모드 습관, 지연 전략을 다룬 서베이 | 분야 전체를 한 번에 인용하기 좋다. 다루는 시스템 대부분이 방식이 아니라 시점을 바꾼다 |

## 4. 알림 묶기와 지연

알림을 묶거나 미루면 행복감이 오르고 인지 부담이 줄지만, 알림을 아예 끄면 역효과가 난다. 휴대폰 전체를 무음으로 하지 않고 대화방별로 연속 알림만 제한하는 방식을 뒷받침한다.

| 연구 | 내용 | MANTA와의 관계 |
| --- | --- | --- |
| Fitz, Kushlev, Jagannathan, Lewis, Paliwal, Ariely. [Batching smartphone notifications can improve well-being](https://doi.org/10.1016/j.chb.2019.07.016). Computers in Human Behavior 101, 2019, pp. 84–94 | 현장 실험(n = 237): 하루 3번 묶어 보내자 집중력, 생산성, 기분이 좋아짐. 알림이 전혀 없으면 불안과 FoMO가 커짐 | 연속 알림 제한(10초에 5개 → 그 방 1분 막음)을 가벼운 묶기로 뒷받침하고, 전체 무음에 반대하는 근거 |
| Okoshi, Ramos, Nozaki, Nakazawa, Dey, Tokuda. [Attelia: reducing user's cognitive load due to interruptive notifications on smart phones](https://ieeexplore.ieee.org/document/7146515). IEEE PerCom 2015, pp. 96–104 | 휴대폰 사용 중 끊김 시점까지 알림을 미룸. 인지 부담 46%(실험실), 33%(16일 현장) 감소 | 시점 기반 지연. MANTA는 연속 알림만 미루고 나머지는 방식을 바꾼다 |
| Pielot, Rello. [Productive, anxious, lonely: 24 hours without push notifications](https://doi.org/10.1145/3098279.3098526) ([arXiv](https://arxiv.org/abs/1612.02314)). MobileHCI 2017 | 하루 동안 알림을 모두 끄자 집중은 잘 됐지만 놓칠까 봐 불안해함 | "항상 전달하되 덜 방해되게"라는 MANTA 입장을 뒷받침 |

## 5. 비슷한 제품

휴대폰 제조사들은 MANTA 신호 중 한두 개를 각각 별도 설정으로 제공한다. 이들을 알림 하나하나에 대한 결정으로 합친 제품은 없고, 감지 방법을 공개한 곳도 없다.

| 제품 기능 | 내용 | MANTA와의 관계 |
| --- | --- | --- |
| Google Pixel [적응형 진동(Adaptive Vibration)](https://support.google.com/pixelphone/answer/2819577?hl=en) (Pixel 7 이상) | 마이크와 기타 센서로 진동 세기를 조절 | 가장 가까운 상용 제품. 진동 세기만 바꾸고, MANTA는 화면·진동·소리를 각각 정한다 |
| Google Pixel 6a 적응형 알림 진동 ([같은 페이지](https://support.google.com/pixelphone/answer/2819577?hl=en)) | 휴대폰이 가만히 화면이 위로 놓여 있으면 알림 진동을 약하게 함 | 떨어짐·밖에서 진동을 조절하는 것과 비슷하다. MANTA는 화면 방향을 따로 보지 않는다 |
| Google Pixel [Flip to Shhh](https://support.google.com/pixelphone/answer/12206413?hl=en) (Pixel 4a 이상) | 화면을 아래로 뒤집어 놓으면 전화를 무음으로 함 | 수동 제스처. MANTA는 뒤집어 둔 폰도 떨어짐·밖으로 보고 따로 다루지 않는다 |
| Android [알림 쿨다운(Notification cooldown)](https://support.google.com/android/answer/9079661) | 짧은 시간에 알림이 많이 오면 소리와 팝업을 줄임 | MANTA 연속 알림 제한과 같은 아이디어지만 기기 전체 단위. MANTA는 대화방별이다 |
| Apple [화면 주시 인식 기능(Attention Aware)](https://support.apple.com/102216) (iPhone X 이상) | TrueDepth 카메라로 사용자가 보고 있으면 알림 소리를 줄임 | "화면 켜짐 → 배너만"과 같은 논리를 시선으로 구현 |
| Apple iOS 예약 요약(Scheduled Summary) ([MacRumors 안내](https://www.macrumors.com/how-to/use-notification-summary), iOS 15 이상) | 급하지 않은 알림을 모아 정한 시간에 전달 | 일정 기반 묶기. MANTA는 연속 알림만 묶는다 |
| Samsung Galaxy [주머니 속 볼륨 높이기](https://www.samsung.com/in/support/mobile-devices/how-to-increase-the-samsung-galaxy-s3-ringtone-volume-when-it-is-in-pocket-or-a-bag) (Galaxy S3 시기) | 주머니나 가방에 있을 때 전화 벨소리를 키움 | 청바지 주머니 논쟁의 업계 선례: 주머니에서는 소리를 키우되 전화에만 적용 |

## 6. 가장 가까운 연구

MANTA와 가장 많이 겹치는 연구와 제품을 가까운 순서로 정리했다. 무엇을 인용해야 하는지, 무엇을 새롭다고 주장하면 안 되는지, 차이를 어떻게 설명할지 확인하는 용도다.

**결론:** MANTA를 그대로 베낀 것은 없지만, 상위 두 논문이 이미 반사음 아이디어와 "위치에 맞춰 알림을 바꾼다"는 아이디어를 했다. MANTA의 가치는 이것들을 알림 하나하나에 대한 결정으로 합친 데 있다.

### 겹치는 정도 순위

| # | 연구/제품 | 종류 | 내용 | MANTA와 겹치는 부분 | 핵심 차이 |
| --- | --- | --- | --- | --- | --- |
| 1 | Diaconita 외. [Do you hear what I hear? Using acoustic probing to detect smartphone locations](https://www.kom.tu-darmstadt.de/publications/DRE+14-1). IEEE PerCom Workshops 2014 | 논문 | 스피커로 짧은 소리를 내고 반사음을 녹음해 백팩, 책상(앞/뒷면), 손, 주머니를 최대 99%로 분류 | **매우 높음.** MANTA가 실험 중인 초음파 주머니·가방 확인과 같은 기법 | 분류에서 멈춘다. MANTA는 가청 한계 근처 초음파를 시험하며, 쓸모가 확인되면 결과를 알림 방식 선택으로 바꾼다 |
| 2 | Diaconita 외. [Bleep bleep! Determining smartphone locations by opportunistically recording notification sounds](https://doi.org/10.4108/icst.mobiquitous.2014.258035). MobiQuitous 2014 | 논문 | 자기 벨소리가 얼마나 묻히는지 듣고 주머니, 가방, 책상을 추정(94% 이상)한 뒤 벨소리 크기를 조절 | **매우 높음.** 휴대폰 위치에 맞춰 알림을 바꾼다는 목표가 같다 | 벨소리가 울린 뒤에야 알고 크기만 바꾼다. MANTA는 울리기 전에 정하고 화면·진동·소리를 각각 정한다 |
| 3 | Google Pixel [적응형 진동(Adaptive Vibration)](https://support.google.com/pixelphone/answer/2819577?hl=en) (Pixel 7 이상) | 제품 | 마이크와 기타 센서로 전화·알림·경보의 진동 세기를 조절 | **높음.** 출시된 센서 기반 알림 조절 | 진동 세기만 바꾸고 방법은 비공개. 소리/배너 선택이나 연속 알림 처리는 없다 |
| 4 | Google Pixel 6a 적응형 알림 진동 ([같은 페이지](https://support.google.com/pixelphone/answer/2819577?hl=en)) | 제품 | 휴대폰이 가만히 화면이 위로 놓여 있으면 알림 진동을 약하게 함 | 떨어짐·밖 알림과 **높음** | 규칙 하나(정지 + 화면 위). MANTA는 조도와 주변 소리(계획)도 본다 |
| 5 | Wiese, Saponas, Brush. [Phoneprioception: enabling mobile phones to infer where they are kept](https://doi.org/10.1145/2470654.2481296). CHI 2013 | 논문 | 가속도계로 주머니/가방 안 여부와 몸에 지님 여부를 약 85%로 추정 | 지님 판단과 **높음** | 위치만 추정하고 알림은 다루지 않는다. MANTA는 IMU의 약 85% 한계를 넘으려고 조도를 함께 보고, 반사음 확인은 시험 중이다 |
| 6 | Android [알림 쿨다운(Notification cooldown)](https://support.google.com/android/answer/9079661) | 제품 | 짧은 시간에 알림이 많이 오면 소리와 팝업을 줄임 | **중상.** MANTA 연속 알림 제한과 같은 아이디어 | 기기 전체 단위. MANTA는 대화방별(10초에 5개 → 그 방 1분 막음) |
| 7 | Samsung [주머니 속 볼륨 높이기](https://www.samsung.com/in/support/mobile-devices/how-to-increase-the-samsung-galaxy-s3-ringtone-volume-when-it-is-in-pocket-or-a-bag) (Galaxy S3 시기) | 제품 | 주머니나 가방에 있으면 전화 벨소리를 키움 | **중간.** "떨어짐·안이면 크게 울림" 규칙과 같은 판단 | 전화에만, 크기만 |
| 8 | Apple [화면 주시 인식 기능(Attention Aware)](https://support.apple.com/102216) (iPhone X 이상) | 제품 | TrueDepth 카메라로 사용자가 보고 있으면 알림 소리를 줄임 | **중간.** "화면 켜짐·잠금 해제 → 배너만"과 같은 논리 | 화면 상태가 아니라 시선을 쓰고, 크기만 바꾼다 |
| 9 | Exler 외. [Investigating the perceptibility of different notification types on smartphones depending on the smartphone position](https://doi.org/10.1145/3123024.3124560). UbiComp/ISWC 2017 Adjunct | 논문 | 휴대폰 위치에 따라 알림 종류별로 얼마나 잘 알아차리는지 측정 | **중간.** MANTA 전제의 근거가 되는 연구 | 시스템이 아니라 사용자 연구. 청바지 주머니 논쟁의 근거로 좋다 |

### 새롭다고 주장하면 안 되는 것

- **반사음으로 주머니나 가방 감지.** Diaconita 2014가 이미 했다. 인용할 것.
- **휴대폰 위치에 따라 알림 바꾸기.** Bleep bleep, Pixel 적응형 진동, Samsung이 이미 각자 방식으로 한다.
- **연속 알림 진정시키기.** Android 알림 쿨다운이 기기 전체 단위로 한다.

### MANTA가 주장할 수 있는 것

우리가 아는 한, 다음을 모두 함께 하는 논문이나 제품은 없다.
- **모든** 알림마다, 울리기 전에 화면·진동·소리를 각각 정한다
- 움직임, 조도, 화면 상태를 합친다
- **대화방별로** 연속 알림을 제한한다
- 메시지를 **절대 버리지 않는다**
- 판단 방법을 공개하고, 상황 판단 밖의 결정은 읽을 수 있는 규칙으로 한다

슬라이드 한 줄 요약:

> MANTA는 폰이 손에 있는지, 밖에 놓였는지, 주머니나 가방 안에 있는지 판단해, 알림마다 화면, 진동, 소리를 각각 정한다.

"최초"라는 표현은 피한다. 필요하면 "우리가 아는 한, 이것들을 합친 시스템은 없다"라고 말한다.

### 주장을 설득력 있게 만들려면

- **작은 비교 실험:** MANTA와 기본 Android(또는 설정 고정 휴대폰)를 비교해 놓친 알림 수와 체감 방해 정도를 측정.
- **실제 휴대폰, 실제 주머니에서 반사음 탐지 확인:** 아직 시험하지 않았고, EchoTag([MobiCom 2015](https://doi.org/10.1145/2789168.2790102))는 가정 환경에서 일주일 뒤 정확도가 크게 떨어졌다.
