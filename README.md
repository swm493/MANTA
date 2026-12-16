# MANTA

모바일 및 유비쿼터스 컴퓨팅

Android Studio에서 저장소 루트를 열고, 실행할 앱의 모듈을 선택합니다. 두 앱은 패키지 ID가 달라 같은 기기에 함께 설치할 수 있습니다. Android 11 이상을 지원합니다.

| 모듈 | 용도 | 패키지 ID | 빌드 작업 |
|---|---|---|---|
| [`collector`](collector/README.md) | 센서 측정 및 CSV 저장 | `dev.manta.collector` | `:collector:assembleDebug` |
| `app` | 센서로 추정한 상황에 맞춰 다른 앱의 알림과 시험 알림 전달 | `dev.manta.app` | `:app:assembleDebug` |

CLI에서 빌드하려면 Android SDK 36을 설치하고 저장소 루트에서 Windows는 `.\gradlew.bat`, macOS/Linux는 `./gradlew` 뒤에 빌드 작업을 붙여 실행합니다.
