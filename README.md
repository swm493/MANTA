# MANTA

다른 앱의 알림이 오면 1초 동안 움직임을 잰 뒤 진동하며 화면을 켜고, 5초 안에 반응이 없으면 소리를 한 번 내는 Android 앱이다. 움직임이 진동 전과 달라진 것도 반응으로 본다. 폰이 손, 책상, 주머니 중 어디에 있는지 맞히지 않고 모든 곳에서 같은 방식으로 알린다. 소리 크기는 폰의 알림 음량과 무관하게 항상 같고, 무음과 진동 모드에서는 소리를 내지 않는다. 모든 처리는 폰 안에서 한다.

CSED 404 모바일 및 유비쿼터스 컴퓨팅, Team Localhost.

**[Figma 흐름도](https://www.figma.com/design/3huNN2fctRpW9n1j2JFgmu/)** · [알림 규칙](docs/alert-rules.md) · [관련 연구](docs/related-work.ko.md) · [센서 시험](docs/phone-sensing.md) · [측정 데이터와 분석](https://github.com/swm493/MANTA_Analysis)

## 알림 방식

| 폰의 상태 | 진동 | 소리 |
|---|---|---|
| 쓰는 중 (화면 켜짐, 잠금 풀림) | 없음 | 없음 (배너만) |
| 그 밖의 모든 경우 | 1초 뒤. 이때 화면도 켬 | 5초 안에 반응(전원 버튼, 잠금 해제, 알림 지우기, 움직임 변화)이 없으면 한 번 |

![MANTA 알림 흐름](docs/images/decision-tree-ko.svg)

규칙은 초안이다. 판단 순서, 알림 세기, 이 방식을 고른 이유는 [알림 규칙](docs/alert-rules.md)에 있다. 규칙을 바꾸면 [Figma 흐름도](https://www.figma.com/design/3huNN2fctRpW9n1j2JFgmu/), 코드, 문서를 함께 고친다.

## 모듈

| 모듈 | 용도 | 패키지 ID | 빌드 작업 |
|---|---|---|---|
| `app` | 다른 앱의 알림과 시험 알림을 진동과 소리로 전달 | `dev.manta.app` | `:app:assembleDebug` |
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

`demo`는 폰이 어떤 방식으로 알렸고 반응이 있었는지 노트북 화면에 보여준다. Node.js만 있으면 되고 외부 패키지는 없다.

1. 노트북에서 `demo/open_demo.cmd`를 연다. 서버가 켜지고 시연 페이지가 열린다.
2. USB 디버깅을 켠 폰을 USB로 연결한다. 서버가 `adb reverse tcp:8770 tcp:8770`을 3초마다 대신 실행하므로, 케이블을 뽑았다 꽂아도 다시 이어진다. 서버 창에 `Phone linked over USB`가 나오면 된다. `adb`는 PATH에서 찾고, 없으면 Android Studio가 설치한 SDK에서 찾는다.
3. MANTA 앱에 `127.0.0.1:8770`을 적고 **주소 저장하고 연결 확인**을 누른다.
4. 앱에서 알림 접근을 켜고 다른 앱의 알림을 받거나, **5초 뒤 시험 알림**을 누른다.

- 페이지 오른쪽 그래프는 진동을 시작한 뒤 소리가 나기까지 5초 동안의 움직임과 각도 변화를 반응 기준과 함께 보여준다. 왜 반응으로 봤는지, 왜 반응이 없다고 봤는지 그 아래에 한 줄로 나온다. 처음 2.4초는 진동 때문에 움직임을 보지 않는다. 그래프는 결과가 정해진 뒤에 그려진다.
- 왼쪽 그림은 폰이 지금 하는 일(움직임 재기, 진동하고 반응 확인, 반응함, 소리 냄)을 보여준다. 오른쪽 아래에는 소리가 났는지만 표시한다.
- 페이지 아래쪽에 소리가 나기 전에 몇 초 만에 무엇으로 반응했는지, 반응이 없어 몇 초에 소리가 났는지 나온다. 소리가 난 뒤의 반응은 재지 않는다.
- 앱 이름, 알림 방식, 반응한 시간, 진동 뒤 5초까지의 움직임과 각도만 보낸다. 알림 제목과 본문은 보내지 않는다. 주소를 비우면 아무것도 보내지 않는다.
- 받은 값은 모두 노트북의 `demo/log/events.jsonl`에 저장한다(한 줄에 하나, Git 제외). 서버를 다시 켜면 최근 50개를 다시 보여준다. 지우려면 서버를 끄고 이 파일을 삭제한다.
- 서버는 노트북 안에서 오는 연결만 받는다. 같은 Wi-Fi나 인터넷에서는 접속할 수 없고, 폰은 USB로만 연결된다.
- 노트북에 연결되지 않아도 알림은 그대로 난다.
- 서버 확인: `node --test demo/manta_demo_server.test.cjs`

## Docs

- [Alert rules](docs/alert-rules.md) (KR, [English summary](docs/alert-rules.en.md))
- [Related work](docs/related-work.en.md) ([KR](docs/related-work.ko.md))
- [Sensor collector usage and CSV format](collector/README.md) (KR)
