<p align="center">
  <img src="docs/images/icon.png" width="96" alt="DataQuota 아이콘">
</p>

<h1 align="center">DataQuota</h1>

<p align="center">
  월 데이터를 하루 몫으로 나눠 쓰게 해 주는 Android 앱<br>
  오늘 몫을 넘기면 셀룰러 데이터를 자동으로 막습니다.
</p>

<p align="center">
  <a href="https://github.com/gudtldn/DataQuota/releases"><img src="https://img.shields.io/github/v/release/gudtldn/DataQuota?include_prereleases&color=1F5FD6" alt="release"></a>
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white" alt="Android 11+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-lightgrey" alt="MIT"></a>
</p>

<p align="center"><sub>A personal Android app that splits a monthly mobile data plan into a daily budget and blocks cellular data once today's share is used up. The UI is Korean only.</sub></p>

---

<p align="center">
  <img src="docs/images/home.png" width="23%" alt="홈 화면">
  <img src="docs/images/home-grace.png" width="23%" alt="임시 해제 중">
  <img src="docs/images/home-blocked-dark.png" width="23%" alt="차단 중 (어두운 테마)">
  <img src="docs/images/settings.png" width="23%" alt="설정 화면">
</p>

## 왜 만들었나

월 데이터가 넉넉하지 않은 요금제를 쓰다 보면 월초에 몰아 쓰고 월말에 버티게 됩니다. OS의 데이터 한도 기능은 "한 달에 얼마"만 막아 줄 뿐, 하루에 얼마씩 쓰면 되는지는 알려 주지 않습니다.

DataQuota는 남은 데이터를 남은 날로 나눠 **오늘 쓸 수 있는 양**을 보여 주고, 그 양을 넘기면 셀룰러 데이터를 막습니다. 오늘 아낀 만큼은 내일부터의 몫에 자동으로 더해지고, 더 쓴 만큼은 줄어듭니다.

## 주요 기능

- **하루 몫 계산**: `(월 총량 − 어제까지 쓴 양) ÷ 남은 일수`. 자정마다 다시 계산해서 아낀 양과 더 쓴 양이 자동으로 반영됩니다.
- **자동 차단**: 오늘 몫을 넘기면 로컬 VPN으로 셀룰러 통신을 막습니다. Wi-Fi에 연결되면 바로 풀립니다.
- **미리 빌리기**: 이후 날짜의 몫을 오늘로 당겨 씁니다. 이후 날짜의 최소 보장량을 넘는 금액은 고를 수 없습니다.
- **임시 해제**: 15 / 30 / 60분 동안 차단 없이 쓰고, 시간이 지나면 자동으로 다시 막습니다.
- **통신사 집계 비율**: 통신사가 폰보다 적게 세는 비율(예: 93%)을 한 번만 넣으면 모든 수치를 통신사 기준으로 보여 줍니다. 지난달 사용량으로 비율을 계산해 주는 도구도 있습니다.
- **마지막 날 예비분**: 주기 마지막 날에는 정해 둔 양(기본 100MB)을 남기고 막아서 월 총량을 넘지 않게 합니다.
- **차단 제외 앱**: 메신저나 은행 앱처럼 차단 중에도 써야 하는 앱을 고를 수 있습니다.
- **알림**: 상시 알림에 오늘 사용량이 보이고, 상태 표시줄 아이콘의 고리도 쓴 만큼 차오릅니다. 경고 비율에 닿거나 차단이 시작·해제될 때 알려 줍니다.
- **꺼지지 않게**: 재부팅이나 앱 업데이트 후 자동으로 다시 시작합니다. 다른 VPN 앱 때문에 차단이 풀리면 알려 주고, 탭 한 번으로 되돌릴 수 있습니다.

## 동작 방식

1. 포그라운드 서비스가 `NetworkStatsManager`로 주기 시작부터의 셀룰러 사용량을 읽습니다. 남은 양이 적을수록 더 자주 확인하고(5분 → 2분 → 30초), 한도에 닿는 순간 시스템 사용량 콜백으로도 깨어납니다.
2. 하루 사용량은 그날 마지막 측정값의 차이로 구합니다. 자정 직전에는 정확한 알람으로 깨어나 마지막 값을 남깁니다.
3. 오늘 사용량이 오늘 한도를 넘고 셀룰러에 연결돼 있으면, 모든 트래픽을 받아서 그냥 버리는 로컬 VPN을 켭니다. 데이터는 기기 밖으로 나가지 않으며 외부 서버도 쓰지 않습니다.

자세한 규칙은 [`docs/FeatureSpec.md`](docs/FeatureSpec.md), 설계 근거는 [`docs/DevelopmentPlan.md`](docs/DevelopmentPlan.md)에 있습니다.

## 설치

1. [Releases](https://github.com/gudtldn/DataQuota/releases)에서 최신 APK를 받아 설치합니다. 출처를 알 수 없는 앱 설치를 허용해야 합니다.
2. 앱을 열면 홈 화면 안내 카드에서 **사용정보 접근**, **VPN 사용 동의**, **알림**을 허용합니다.
3. 배터리 최적화에서 빼 줍니다. 시스템 설정 → 앱 → DataQuota → 배터리 → **제한 없음**. 또는 PC에서:
   ```bash
   adb shell dumpsys deviceidle whitelist +dev.gudtldn.dataquota
   ```
4. 설정 화면에서 월 데이터 총량과 주기 시작일을 넣고 저장합니다.

> [!TIP]
> 만약을 위해 시스템 설정의 **데이터 사용 한도**도 월 총량보다 조금 낮게 걸어 두세요. 앱이 꺼지거나 핫스팟으로 쓰는 경우에도 OS가 마지막으로 막아 줍니다.

## 알려진 한계

- **다른 VPN 앱과 동시에 쓸 수 없습니다.** Android는 VPN을 하나만 켤 수 있습니다. Always-on VPN도 지원하지 않습니다.
- **핫스팟(테더링) 트래픽은 막지 못합니다.** 위 팁처럼 OS 데이터 한도를 함께 쓰세요.
- 시스템 집계는 통신사 청구량과 조금 다릅니다. 통신사 집계 비율로 맞춥니다.
- 듀얼 SIM은 따로 나누지 않고 모든 셀룰러 사용량을 합쳐서 봅니다.
- 개인용으로 만들어 한국어만 지원하며, 실사용 검증은 기기 한 대에서 진행 중입니다.

## 개발

| 항목 | 버전 |
|---|---|
| Android Studio | Rabbit 2 (2026.2.2) 이상 |
| AGP / Gradle / Kotlin | 9.5 / 9.8 / 2.4 |
| minSdk / targetSdk | 30 (Android 11) / 37 |
| 주요 라이브러리 | Jetpack Compose (Material 3), Hilt, Room, DataStore |

```bash
./gradlew assembleDebug             # 디버그 APK
./gradlew test                      # 단위 테스트
./gradlew connectedDebugAndroidTest # 계측 테스트 (에뮬레이터 또는 기기 필요)
```

Gradle 데몬은 `gradle/gradle-daemon-jvm.properties`에 따라 JDK 25로 실행되고, 없으면 Gradle이 받아 옵니다.

### 릴리즈 서명

저장소 루트에 `keystore.properties`가 있으면 release 빌드가 그 키로 서명합니다. 이 파일과 `*.jks`는 `.gitignore`에 들어 있어 커밋되지 않습니다.

```properties
storeFile=dataquota-release.jks
storePassword=...
keyAlias=dataquota
keyPassword=...
```

릴리즈 절차:

1. `app/build.gradle.kts`의 `versionCode`를 올리고 `versionName`을 바꿉니다.
2. `./gradlew clean assembleRelease`
3. `git tag -a vX.Y.Z -m "..."`, `git push origin vX.Y.Z`
4. `gh release create vX.Y.Z app/build/outputs/apk/release/app-release.apk --prerelease`

> [!IMPORTANT]
> 같은 앱을 덮어쓰기로 업데이트하려면 릴리즈마다 **같은 키**로 서명해야 합니다. 키 파일과 비밀번호를 잃어버리면 앱을 지우고 다시 설치해야 하고, 사용 기록도 사라집니다.

## 라이선스

[MIT](LICENSE)
