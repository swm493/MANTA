# MANTA

다른 앱의 알림을 받아, 휴대폰이 책상 위인지, 손에 있는지, 주머니나 가방 안인지 센서로 추정하고 그에 맞춰 진동, 소리, 화면 중 하나로 다시 알리는 Android 앱이다. 판단에는 움직임 센서와 스피커·마이크로 재는 초음파 반향을 쓴다.

CSED 404 모바일 및 유비쿼터스 컴퓨팅, Team Localhost.

## 모듈

| 모듈 | 용도 | 패키지 ID | 빌드 작업 |
|---|---|---|---|
| `app` | 센서로 추정한 상황에 맞춰 다른 앱의 알림과 시험 알림 전달 | `dev.manta.app` | `:app:assembleDebug` |
| [`collector`](collector/README.md) | 센서 측정 및 CSV 저장 | `dev.manta.collector` | `:collector:assembleDebug` |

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

## 알림 판단

![MANTA 알림 판단 흐름](docs/images/how-it-works.svg)

규칙은 초안이고 일부 단계는 아직 앱에 없다. 단계별 설명은 [알림 결정 트리](docs/decision-tree-draft.ko.md), 알림 세기와 센서 기준값은 [상황별 알림 설정](docs/situation-alert-draft.md)에 있다.

`app`을 고치기 전에 [Figma의 MANTA 앱 알림 흐름도](https://www.figma.com/design/3huNN2fctRpW9n1j2JFgmu/)에서 알림 수신부터 전달까지 흐름을 확인한다. 알림 규칙을 바꾸면 흐름도, 코드, [`docs/situation-alert-draft.md`](docs/situation-alert-draft.md)를 함께 고친다.

## Docs

- [Alert decision tree](docs/decision-tree-draft.en.md) ([KR](docs/decision-tree-draft.ko.md))
- [Situation-based alert settings](docs/situation-alert-draft.md) (KR)
- [Related work](docs/related-work.en.md) ([KR](docs/related-work.ko.md))
- [Closest work](docs/closest-work.en.md) ([KR](docs/closest-work.ko.md))
- [Sensor collector usage and CSV format](collector/README.md) (KR)
