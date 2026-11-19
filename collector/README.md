# MANTA 센서 수집기

Android 센서 수집기. Android 센서 프레임워크가 앱에 노출하는 센서를 탐색해 세션별 CSV를 저장합니다.

## 실행

Android Studio에서 저장소 루트를 열고 Android 11 이상 기기에서 `collector`를 실행합니다. CLI에서는 Android SDK 36을 설치한 뒤 저장소 루트에서 Windows는 `.\gradlew.bat :collector:assembleDebug`, macOS/Linux는 `./gradlew :collector:assembleDebug`를 실행합니다.

절단 경계 테스트는 `:collector:testDebugUnitTest`로 실행합니다. Windows에서 프로젝트 경로에 한글이 있으면 Gradle 테스트 프로세스가 클래스를 찾지 못할 수 있으므로, 이 경우 영문 경로에 체크아웃해 실행합니다.

1. **측정 이름**에 `타이트한 바지 주머니에서 걷기`처럼 지금 측정할 상황을 적습니다.
2. **측정 시작**을 누릅니다. 접근이 필요한 센서는 처음에 권한을 요청합니다. 앱 알림을 허용하면 알림에서도 측정을 끝낼 수 있습니다.
3. **측정 종료**를 누릅니다. 화면을 꺼도 측정하며, 세션은 5분 후 자동 종료합니다.
4. 파일 앱의 **다운로드/MANTA**에서 세션별 CSV를 가져옵니다.

분류기 학습 데이터를 모을 때는 세션마다 실제 상황과 동작을 측정 이름에 적습니다. 예를 들어 `바지 주머니_밀착_걷기`와 `바지 주머니_헐렁_앉기`를 별도 세션으로 기록합니다.

## CSV

센서 이벤트 하나당 한 줄입니다. 연속 센서는 50 Hz를 요청하며 실제 간격은 기기에 따라 달라집니다. 변화·트리거 센서는 이벤트가 발생할 때 기록합니다. 센서 등록은 첫 5초가 지난 뒤 시작합니다. 조도 같은 변화 감지 센서의 최초값도 이때 받습니다. 종료 직전 5초의 표본은 제외합니다. 10초 이하 세션에는 센서 표본이 남지 않습니다.

| 필드 | 의미 |
|---|---|
| `epoch_ms` / `elapsed_ns` | 시작 시각 기반 UTC epoch 밀리초 / 세션 시작부터 나노초 |
| `name` | 입력한 측정 이름 |
| `event` | `sample` 센서 표본, `state` 1초 간격 기기 상태, `session_end` 측정 종료 시각, `registered` 등록 성공, `unavailable` 등록 실패, `permission_denied` 접근 거부, `disconnected` 연결 해제, `trigger_rearm_failed` 트리거 재등록 실패 |
| `sensor_id` | 같은 종류 센서를 구별하기 위한 세션 내 번호 |
| `sensor_type`, `sensor_type_name`, `sensor_name` | Android 센서 타입 번호, 타입 문자열, 기기에서 보고한 이름 |
| `accuracy`, `values` | Android 정확도 코드와 공백으로 구분한 모든 원시 값. 값의 단위와 순서는 센서 타입에 따라 다릅니다. |
| `interactive` | Android의 상호작용 활성 상태. Always-On Display처럼 켜져 보여도 상호작용할 수 없는 경우는 `false`일 수 있습니다. |

Android 센서 목록에 포함된 하드웨어 센서와 파생 센서가 대상입니다. 같은 타입의 센서가 여러 개면 각각 등록합니다. 카메라와 GPS는 수집하지 않습니다.

마이크 권한을 허용하면 `sensor_id=0`, `sensor_type_name=manta.audio.rms_dbfs`로 1초 구간의 RMS를 추가합니다. 표본 시각은 구간을 읽은 시점입니다. `values`는 디지털 최대 신호 대비 상대 크기(dBFS)이며, 보정된 소음계 값(dB SPL)이 아닙니다. 무음의 기록 하한은 -96 dBFS입니다. 마이크 권한이 없거나 시스템이 입력을 음소거하면 해당 상태를 기록하고 다른 센서 수집은 계속합니다. 원본 음성은 저장하지 않습니다.

같은 1초 구간에 `sensor_id=-1`, `sensor_type_name=manta.audio.band_energy`도 저장합니다. `values`는 **저역 dBFS, 중역 dBFS, 고역 dBFS, 고역 에너지 비율** 순서로 공백 구분합니다. 저역은 DC를 제외한 500 Hz 미만, 중역은 500 Hz 이상 2 kHz 미만, 고역은 2~8 kHz입니다. 비율은 dB로 변환하기 전의 고역 에너지를 세 대역의 합으로 나눈 값(0~1)입니다. 무음이면 각 대역은 -96 dBFS, 비율은 0입니다.
