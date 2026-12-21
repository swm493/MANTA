# MANTA

다른 앱의 알림이 오면 휴대폰이 책상 위인지, 손에 있는지, 주머니나 가방 안인지 추정하고, 그에 맞춰 화면, 진동, 소리를 조절해 알리는 Android 앱이다. 판단은 폰 안에서 CNN이 하며, 움직임(선형 가속도, 자이로스코프), 조도, 화면 기울기를 쓴다.

CSED 404 모바일 및 유비쿼터스 컴퓨팅, Team Localhost.

**[Figma 흐름도](https://www.figma.com/design/3huNN2fctRpW9n1j2JFgmu/)** · [알림 규칙](docs/alert-rules.md) · [관련 연구](docs/related-work.ko.md) · [측정 데이터와 분석](https://github.com/swm493/MANTA_Analysis)

## 알림 판단

| 폰의 위치 | 화면 | 진동 | 소리 |
|---|---|---|---|
| 손에 쥠 | 어두우면 켬 | 움직임이 클수록 세게 | 없음 |
| 책상 등 밖에 둠 | 어두우면 켬 | 주변이 시끄러울수록 세게 | 주변이 시끄러울수록 크게 |
| 주머니나 가방 안 | 켜지 않음 | 가장 세게 | 진동하고 3초 뒤에도 화면이 꺼져 있으면 크게 |

확신이 80% 미만이면 최대 30초 더 감지한 뒤 알린다.

![MANTA 알림 판단 흐름](docs/images/how-it-works.svg)

규칙은 초안이다. 판단 순서, 알림 세기, 센서 판단은 [알림 규칙](docs/alert-rules.md)에 있다. 규칙을 바꾸면 [Figma 흐름도](https://www.figma.com/design/3huNN2fctRpW9n1j2JFgmu/), 코드, 문서를 함께 고친다.

## 모듈

| 모듈 | 용도 | 패키지 ID | 빌드 작업 |
|---|---|---|---|
| `app` | 센서로 추정한 상황에 맞춰 다른 앱의 알림과 시험 알림 전달 | `dev.manta.app` | `:app:assembleDebug` |
| [`collector`](collector/README.md) | 센서 측정 및 CSV 저장 | `dev.manta.collector` | `:collector:assembleDebug` |

[`demo`](#시연)는 Android 모듈이 아니라 노트북에서 실행하는 시연 페이지다.

패키지 ID가 달라 두 앱을 같은 기기에 함께 설치할 수 있다. `collector`로 모은 데이터는 [MANTA_Analysis](https://github.com/swm493/MANTA_Analysis)에서 본다.

## 요구 사항

- Android 11(API 30) 이상 기기
- Android SDK 36
- Android Studio 또는 Gradle CLI

## 빌드

Android Studio에서는 저장소 루트를 열고 실행할 모듈을 고른다. CLI에서는 저장소 루트에서 실행한다.

```bash
./gradlew :app:assembleDebug
./gradlew :collector:assembleDebug
```

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :collector:assembleDebug
```

## 시연

`demo`는 폰이 알림을 어떻게 판단했고 어떤 방식으로 알렸는지 노트북 화면에 보여준다. Node.js만 있으면 되고 외부 패키지는 없다.

1. 노트북에서 `demo/open_demo.cmd`를 연다. 서버가 켜지고 시연 페이지가 열린다.
2. 폰을 노트북과 같은 Wi-Fi에 연결한다. MANTA 앱에 페이지 위쪽의 주소(예: `192.168.0.10:8770`)를 적고 **주소 저장하고 연결 확인**을 누른다.
3. 앱에서 알림 접근을 켜고 다른 앱의 알림을 받거나, **10초 뒤 시험 알림**을 누른다.

학교 Wi-Fi처럼 기기끼리 통신을 막는 곳에서는 폰의 핫스팟에 노트북을 연결한다. USB를 쓰려면 아래 명령을 실행하고 앱에 `127.0.0.1:8770`을 적는다.

```powershell
adb reverse tcp:8770 tcp:8770
```

- 앱 이름, 센서값, 판단, 알림 방식만 보낸다. 알림 제목과 본문은 보내지 않는다. 주소를 비우면 아무것도 보내지 않는다.
- 받은 값은 80%가 안 돼 기다린 확인의 CNN 확률까지 모두 노트북의 `demo/log/events.jsonl`에 저장한다(한 줄에 하나, Git 제외). 서버를 다시 켜면 최근 50개를 다시 보여준다. 지우려면 서버를 끄고 이 파일을 삭제한다.
- 전송은 암호화하지 않으므로 믿을 수 있는 네트워크에서만 쓴다. 페이지는 노트북에서만 열린다.
- 판단은 폰에서 하며 노트북에 연결되지 않아도 알림은 그대로 난다.
- 서버 확인: `node --test demo/manta_demo_server.test.cjs`

## Docs

- [Alert rules](docs/alert-rules.md) (KR, [English summary](docs/alert-rules.en.md))
- [Related work](docs/related-work.en.md) ([KR](docs/related-work.ko.md))
- [Sensor collector usage and CSV format](collector/README.md) (KR)
