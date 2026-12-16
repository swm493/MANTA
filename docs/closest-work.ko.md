# MANTA와 가장 비슷한 연구·제품

[English](closest-work.en.md) · 전체 조사: [related-work.ko.md](related-work.ko.md)

> 2026-12-16 작성. MANTA와 가장 많이 겹치는 연구와 제품을 가까운 순서로 정리했다. 무엇을 인용해야 하는지, 무엇을 새롭다고 주장하면 안 되는지, 차이를 어떻게 설명할지 확인하는 용도다.

**결론:** MANTA를 그대로 베낀 것은 없지만, 상위 두 논문이 이미 반사음 아이디어와 "위치에 맞춰 알림을 바꾼다"는 아이디어를 했다. MANTA의 가치는 이것들을 알림 하나하나에 대한 결정으로 합친 데 있다.

## 겹치는 정도 순위

| # | 연구/제품 | 종류 | 내용 | MANTA와 겹치는 부분 | 핵심 차이 |
| --- | --- | --- | --- | --- | --- |
| 1 | Diaconita 외. [Do you hear what I hear? Using acoustic probing to detect smartphone locations](https://www.kom.tu-darmstadt.de/publications/DRE+14-1). IEEE PerCom Workshops 2014 | 논문 | 스피커로 짧은 소리를 내고 반사음을 녹음해 백팩, 책상(앞/뒷면), 손, 주머니를 최대 99%로 분류 | **매우 높음.** MANTA의 초음파 주머니·가방 확인과 같은 기법 | 분류에서 멈춘다. MANTA는 가청 한계 근처 초음파를 쓰고 결과를 알림 방식 선택으로 바꾼다 |
| 2 | Diaconita 외. [Bleep bleep! Determining smartphone locations by opportunistically recording notification sounds](https://doi.org/10.4108/icst.mobiquitous.2014.258035). MobiQuitous 2014 | 논문 | 자기 벨소리가 얼마나 묻히는지 듣고 주머니, 가방, 책상을 추정(94% 이상)한 뒤 벨소리 크기를 조절 | **매우 높음.** 휴대폰 위치에 맞춰 알림을 바꾼다는 목표가 같다 | 벨소리가 울린 뒤에야 알고 크기만 바꾼다. MANTA는 울리기 전에 정하고 진동·소리·배너 중에서 고른다 |
| 3 | Google Pixel [적응형 진동(Adaptive Vibration)](https://support.google.com/pixelphone/answer/2819577?hl=en) (Pixel 7 이상) | 제품 | 마이크와 기타 센서로 전화·알림·경보의 진동 세기를 조절 | **높음.** 출시된 센서 기반 알림 조절 | 진동 세기만 바꾸고 방법은 비공개. 소리/배너 선택이나 연속 알림 처리는 없다 |
| 4 | Google Pixel 6a 적응형 알림 진동 ([같은 페이지](https://support.google.com/pixelphone/answer/2819577?hl=en)) | 제품 | 휴대폰이 가만히 화면이 위로 놓여 있으면 알림 진동을 약하게 함 | 지니지 않음 분기와 **높음** | 규칙 하나(정지 + 화면 위). MANTA 분기는 조도, 음량, 화면 아래도 확인한다 |
| 5 | Wiese, Saponas, Brush. [Phoneprioception: enabling mobile phones to infer where they are kept](https://doi.org/10.1145/2470654.2481296). CHI 2013 | 논문 | 가속도계로 주머니/가방 안 여부와 몸에 지님 여부를 약 85%로 추정 | "사람이 지니고 있나" 단계와 **높음** | 위치만 추정하고 알림은 다루지 않는다. MANTA는 IMU의 약 85% 한계를 넘으려고 반사음 확인을 더한다 |
| 6 | Android [알림 쿨다운(Notification cooldown)](https://support.google.com/android/answer/9079661) | 제품 | 짧은 시간에 알림이 많이 오면 소리와 팝업을 줄임 | **중상.** MANTA 연속 알림 제한과 같은 아이디어 | 기기 전체 단위. MANTA는 대화방별(10초에 5개 → 그 방 1분 막음) |
| 7 | Samsung [주머니 속 볼륨 높이기](https://www.samsung.com/in/support/mobile-devices/how-to-increase-the-samsung-galaxy-s3-ringtone-volume-when-it-is-in-pocket-or-a-bag) (Galaxy S3 시기) | 제품 | 주머니나 가방에 있으면 전화 벨소리를 키움 | **중간.** "주머니면 소리" 규칙과 같은 판단 | 전화에만, 크기만 |
| 8 | Apple [화면 주시 인식 기능(Attention Aware)](https://support.apple.com/102216) (iPhone X 이상) | 제품 | TrueDepth 카메라로 사용자가 보고 있으면 알림 소리를 줄임 | **중간.** "화면 켜짐·잠금 해제 → 배너만"과 같은 논리 | 화면 상태가 아니라 시선을 쓰고, 크기만 바꾼다 |
| 9 | Exler 외. [Investigating the perceptibility of different notification types on smartphones depending on the smartphone position](https://doi.org/10.1145/3123024.3124560). UbiComp/ISWC 2017 Adjunct | 논문 | 휴대폰 위치에 따라 알림 종류별로 얼마나 잘 알아차리는지 측정 | **중간.** MANTA 전제의 근거가 되는 연구 | 시스템이 아니라 사용자 연구. 청바지 주머니 논쟁의 근거로 좋다 |

## 새롭다고 주장하면 안 되는 것

- **반사음으로 주머니나 가방 감지.** Diaconita 2014가 이미 했다. 인용할 것.
- **휴대폰 위치에 따라 알림 바꾸기.** Bleep bleep, Pixel 적응형 진동, Samsung이 이미 각자 방식으로 한다.
- **연속 알림 진정시키기.** Android 알림 쿨다운이 기기 전체 단위로 한다.

## MANTA가 주장할 수 있는 것

우리가 아는 한, 다음을 모두 함께 하는 논문이나 제품은 없다.
- **모든** 알림마다, 울리기 전에 진동·소리·배너 중 하나를 고른다
- 움직임, 화면 상태, 방향, 반사음 확인을 합친다
- **대화방별로** 연속 알림을 제한한다
- 메시지를 **절대 버리지 않는다**
- 비공개 모델 대신 읽을 수 있는 규칙을 쓴다

슬라이드 한 줄 요약:

> MANTA는 몸에 지님 감지와 초음파 반사음 확인을 합쳐, 알림마다 진동할지, 소리를 낼지, 배너만 띄울지를 고른다.

"최초"라는 표현은 피한다. 필요하면 "우리가 아는 한, 이것들을 합친 시스템은 없다"라고 말한다.

## 주장을 설득력 있게 만들려면

- **작은 비교 실험:** MANTA와 기본 Android(또는 설정 고정 휴대폰)를 비교해 놓친 알림 수와 체감 방해 정도를 측정.
- **실제 휴대폰, 실제 주머니에서 반사음 탐지 확인:** 아직 시험하지 않았고, EchoTag([MobiCom 2015](https://doi.org/10.1145/2789168.2790102))는 가정 환경에서 일주일 뒤 정확도가 크게 떨어졌다.
