# DataQuota — 요금제 데이터 일할 관리 앱 개발 계획

> 작성일: 2026-08-02
> 최종 갱신: 2026-11-01 (코드 리뷰 후속 작업 R1~R13 반영 — 9-4절)
> **정책·차용·수동 보정 규칙은 [FeatureSpec.md](FeatureSpec.md)가 최신입니다.** 아래 2-4절의 두 정책(동적/고정+원장) 구상은 동적 정책 하나로 통일되었습니다.
> 상태: **MVP 완료 (2026-10-13).** 감시 루프·홈 화면·설정 화면·경고/차단 알림까지 구현했고 단위 테스트 126개가 통과한다. 2026-10-31에 빌드 기반을 최신으로 올리고 코드 리뷰를 했으며, 2026-11-01에 리뷰 후속 작업을 모두 반영했다(9-4절). 남은 일은 실기기 검증(7절)이다.

---

## 1. 배경과 목표

폰 요금제의 월 데이터(예: 2.4GB)를 그달 일수로 나눠 매일 정해진 양(약 80MB)만 쓰도록 강제하고, 한도를 넘기면 자동으로 데이터를 차단하는 개인용 앱을 만든다. 여기에 **미래 날짜의 몫을 미리 끌어 쓰기(차용)**, **오늘 아낀 몫을 남은 날에 재분배하기** 같은 유연한 조정 기능을 더한다.

출시 계획이 없는 1인용 사이드로드 앱이므로 Play Store 정책 제약(VPN 앱 심사 등)에서 자유롭고, ADB·개발자 옵션을 전제한 설정도 허용된다. 반면 개발자는 C++/Windows 경험은 많으나 Android·Kotlin은 처음이므로, 코드 구조는 **안드로이드 표준 스택을 정석대로 익힐 수 있는 형태**로 잡는다.

### 현재 프로젝트 상태

MVP 구현 완료(2026-11-01 기준). 기능별 동작과 구현 상태는 [FeatureSpec.md](FeatureSpec.md)를 본다.

| 항목 | 값 |
|---|---|
| namespace / applicationId | `dev.gudtldn.dataquota` |
| minSdk / targetSdk / compileSdk | 30 / 37 / 37 |
| AGP / Gradle / Kotlin | 9.5.0 / 9.8.2 / 2.4.21 |
| Compose BOM | 2026.09.00 |
| **KSP / Hilt / Room** | **`2.3.13` / `2.60.1` / `2.8.5`** (Room 스키마는 Room Gradle 플러그인으로 내보낸다) |
| 빌드 확인 | `./gradlew build` 통과 — lint 오류 0, 단위 테스트 136개. 인스트루먼트 테스트(VPN 차단, DB 마이그레이션)는 컴파일만 확인했다 — VPN 차단 테스트는 2026-09-06 에뮬레이터에서 통과 |
| DB | Room 스키마 버전 2 (1 → 2 AutoMigration) |
| 소스 | 2-5절 패키지 구조대로 구현. 화면은 홈·설정 두 개(히스토리 제외) |

AGP 9.5는 Gradle 9.6 이상과 Android Studio Rabbit 2(2026.2.2) 이상이 필요하다. IDE를 항상 최신으로 쓴다는 전제로 맞춘 버전이다.

**개발 환경 주의 — JDK가 두 개다.** Android Studio는 내장 JBR(**25**)로 빌드하지만, 터미널에서 그냥 `gradlew`를 치면 PATH의 Oracle JDK(**21**)가 잡혀 IDE와 다른 환경이 된다. 커맨드라인 빌드 시 다음을 앞에 붙인다:

```powershell
$env:JAVA_HOME = "C:\Users\gudtl\AppData\Local\Programs\Android Studio\jbr"
```

> 참고(2026-10-31): `gradle/gradle-daemon-jvm.properties`(`toolchainVersion=25`)가 있어서, 런처가 JDK 21이어도 빌드를 실제로 돌리는 Gradle 데몬은 JDK 25로 뜬다(맞는 JDK가 없으면 Gradle이 받아 온다). Linux 빌드 환경에서 `Launcher JVM: 21` / `Daemon JVM: Compatible with Java 25`로 확인했다. 위 설정은 런처까지 IDE의 JBR로 맞추고 싶을 때만 필요하다.

SDK는 `android-37.0` 플랫폼만 설치되어 있으며 compileSdk 37에 충분하다.

---

## 2. 핵심 기술 결정과 근거

### 2-1. 측정 — `NetworkStatsManager` + 자체 스냅샷 차분

**결정:** 시스템의 `NetworkStatsManager`로 **청구주기 시작 ~ 현재**의 셀룰러 누적 바이트를 읽고, 폴링할 때마다 그 값을 Room에 스냅샷으로 쌓아 **일별 사용량을 스냅샷 차분으로 유도**한다.

```kotlin
networkStatsManager.querySummaryForDevice(
    NetworkCapabilities.TRANSPORT_CELLULAR,
    null,              // subscriberId — Android 11+에서는 null만 허용(모든 SIM 합산)
    cycleStartMs,
    System.currentTimeMillis(),
).let { it.rxBytes + it.txBytes }
```

**변경 사유 — 왜 차분 방식인가**

`NetworkStatsManager`는 내부적으로 약 2시간 단위 버킷에 사용량을 기록하고, 조회 구간이 버킷 경계와 어긋나면 **비례 배분으로 보간한 근사값**을 돌려준다. 따라서 "오늘 자정~현재"처럼 짧은 구간을 직접 물어보면 오차가 눈에 띄게 커진다. 반면 **월초~현재처럼 긴 구간은 경계 오차의 비중이 작아 정확도가 높다.**

그래서 긴 구간의 누적값만 신뢰하고, 일별 값은 `오늘 마지막 스냅샷 − 어제 마지막 스냅샷`으로 앱이 직접 계산한다. 시스템 버킷 해상도와 무관하게 일별 정확도가 확보된다.

**대안 검토**

| 대안 | 평가 |
|---|---|
| 시스템에 일별 구간을 그대로 질의 | 코드는 가장 짧지만 위 보간 오차를 그대로 떠안는다. 하루 80MB 예산에서 수 MB 오차는 치명적 |
| VpnService로 패킷을 통과시키며 직접 카운트 | 가장 정확하나 `tun2socks` 수준의 사용자 공간 TCP/IP 포워딩이 필요하고, VPN 상시 가동 + 배터리·성능 부담이 크다. 측정만을 위해 치를 비용이 아님 |
| **채택안 (누적 조회 + 자체 차분)** | 시스템이 커널 레벨에서 이미 정확히 세어 둔 값을 재사용하면서, 앱은 샘플링 시점만 통제해 해상도 문제를 우회 |

**필요 권한:** `PACKAGE_USAGE_STATS`
매니페스트 선언 + `AppOpsManager.unsafeCheckOpNoThrow`로 상태 확인(API 36에서 deprecated — 9절 R9) + `Settings.ACTION_USAGE_ACCESS_SETTINGS`로 사용자 유도. 개발 중에는 아래 한 줄로 즉시 부여 가능:

```bash
adb shell appops set dev.gudtldn.dataquota GET_USAGE_STATS allow
```

**통신사 집계와의 오차:** 시스템 카운터는 통신사 과금 기준과 완전히 일치하지 않는다(무과금 트래픽, 헤더 계산 방식 차이 등). 설정에 **수동 보정값(offset)** 필드를 두어 통신사 앱에서 확인한 실제 사용량과 맞출 수 있게 한다.

> ✅ **API 검증됨(2026-08-03).** `android-37.0` jar 검사 결과 위 시그니처가 그대로 존재한다: `public NetworkStats$Bucket querySummaryForDevice(int, String, long, long)`. 앱별 조회용 `queryDetailsForUid(int, String, long, long, int)`, `querySummary(int, String, long, long)`도 확인했다.

---

### 2-2. 차단 — `BlockingEngine` 추상화 + VpnService 기본 구현

**결정:** 차단 수단을 인터페이스로 추상화하고, **로컬 VpnService(전체 드롭)를 기본 엔진**으로 구현한다. Shizuku 기반 실제 데이터 OFF는 동일 인터페이스의 두 번째 구현으로 Phase 6에서 선택적으로 추가한다.

```kotlin
interface BlockingEngine {
    val id: EngineId                          // VPN / SHIZUKU / NOTIFY_ONLY
    suspend fun isAvailable(): Boolean
    suspend fun setBlocked(blocked: Boolean): Result<Unit>
    val state: StateFlow<BlockingState>
}
```

**변경 사유 — 개발자 모드로는 왜 안 되는가**

일반 앱은 모바일 데이터 스위치를 제어할 수 없다. ADB로 열리는 문을 하나씩 검증하면:

| 경로 | 가능 여부 | 이유 |
|---|---|---|
| `pm grant ... WRITE_SECURE_SETTINGS` | ❌ | 권한 부여 자체는 **된다**(protectionLevel에 `development` 포함). 그러나 이것으로 쓸 수 있는 `Settings.Global.MOBILE_DATA` 값은 Android 5 이후 텔레포니 스택의 실제 상태와 연동되지 않아, 값만 바뀌고 데이터는 그대로 흐른다 |
| `MODIFY_PHONE_STATE` (`setDataEnabled()`의 실제 요구 권한) | ❌ | `signature\|privileged`만 있고 `development`가 없어 `pm grant`가 거부된다. 시스템 파티션 설치 또는 플랫폼 키 서명이 필요 |
| **Shizuku** (무선 디버깅으로 shell UID 프로세스 상주) | ✅ | `adb shell svc data disable`이 동작한다는 사실이 곧 shell UID가 `MODIFY_PHONE_STATE`를 보유한다는 증거. Shizuku는 그 프로세스를 상주시키고 앱이 IPC로 `ITelephony.setDataEnabled()`를 호출하게 해준다 |

남는 현실적 경로는 **VPN 드롭**과 **Shizuku** 둘뿐이다.

**대안 비교**

| 방식 | 차단 신뢰성 | 상시성 | 비용 |
|---|---|---|---|
| **로컬 VPN 드롭 (채택)** | 앱 트래픽 전부 차단. 단, 전파상 "연결됨"이라 앱들은 타임아웃으로 실패 | **재부팅·Doze 무관하게 항상 동작** | 다른 VPN과 동시 사용 불가 |
| Shizuku → 진짜 데이터 OFF | 완벽 (시스템 스위치 그 자체) | 재부팅마다 무선 디버깅으로 재활성화 필요, 그 전까진 **차단 불능** | Shizuku 설치 + 매 재부팅 수동 조작 |
| root (`svc data disable`) | 완벽 | 항상 동작 | 폰 루팅 필요 |
| Device Owner (`dpm set-device-owner`) | 데이터 토글 API 자체가 없음. Always-on VPN 강제에만 유용 | — | 구글 계정 등록 전 상태여야 해서 **기기 초기화 필요** |

**왜 VPN이 최선인가**

이 앱의 가치는 **차단이 언제나 걸린다는 보장**에서 나온다. Shizuku는 차단 품질은 완벽하지만 재부팅 직후 구멍이 생기며, 하필 그 시점은 앱들이 일제히 동기화를 돌려 데이터를 많이 쓰는 순간이다. VPN은 품질이 약간 낮은(연결은 유지되고 통신만 실패) 대신 **구멍이 없다.**

인터페이스로 분리해 두면 나중에 "가능하면 Shizuku, 아니면 VPN" 폴백 체인으로 확장할 수 있으므로, 초기 선택이 미래를 막지 않는다.

**VpnService 구현 요점**

- `Builder`에 IPv4/IPv6 더미 주소(`10.215.173.1/32`, `fd00::1/128`)와 기본 경로(`0.0.0.0/0`, `::/0`)를 등록해 **모든 트래픽을 터널로 유인**한 뒤, tun fd에서 읽은 패킷을 어디에도 전달하지 않고 버린다. 별도 스레드에서 `read()` 후 폐기해 버퍼 포화로 인한 이상 동작을 막는다.
- `addDisallowedApplication()`으로 **화이트리스트 앱은 터널 밖으로 우회**시킨다 (전화/문자, 통신사 앱, 메신저 등 사용자 지정).
- `VpnService.prepare()` 동의는 최초 1회.
- **Always-on VPN은 쓰지 않는다** (2026-10-31 정정 — 처음에는 "켜두면 견고성이 올라간다"고 적었다). 이 앱은 차단할 때만 터널을 연다. 그런데 Always-on을 켜면 시스템은 터널이 없는 평소 상태를 "연결 실패"로 보고 닫을 수 없는 알림을 띄우고, 'VPN 없는 연결 차단'까지 켜면 평소에도 모든 통신이 막힌다. 시스템이 Always-on으로 보내는 시작 요청(`android.net.VpnService` 액션)도 `DataQuotaVpnService`가 처리하지 않는다. VPN 서비스에 `android.net.VpnService.SUPPORTS_ALWAYS_ON=false` 메타데이터를 넣어 설정에서 고를 수 없게 막았다(9절 R1).
- Android 14+ FGS 타입 필수 → `foregroundServiceType="specialUse"` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 선언.

**Wi-Fi 오차단 방지**

한도를 넘겨도 Wi-Fi에서는 자유롭게 써야 하므로 **활성 네트워크가 셀룰러일 때만 VPN을 올린다.**

⚠️ 주의점 — VPN이 켜지면 기본 네트워크가 VPN으로 바뀌어 판정이 왜곡된다. 따라서 `ConnectivityManager.registerNetworkCallback()`에 전송수단별 요청을 **별도로** 걸어 독립적으로 추적한다. 구현(`ConnectivityMonitor`)은 셀룰러 쪽(`TRANSPORT_CELLULAR`)을 추적해 판정에 쓴다.

**이 방식이 Wi-Fi에서 맞게 동작하는 진짜 이유 (2026-10-31 리뷰).** 셀룰러는 Wi-Fi에 붙은 뒤에도 끊기지 않는 경우가 많다 — 개발자 옵션의 '모바일 데이터 항상 활성화'는 AOSP 기본값이 켜짐이다. 그런데도 Wi-Fi로 바뀌면 `onLost`가 오는 건, `CHANGE_NETWORK_STATE` 권한이 없는 앱의 listen 요청에 시스템이 `NET_CAPABILITY_FOREGROUND`를 자동으로 붙여서 **백그라운드로 내려간 셀룰러를 '끊김'으로 보고하기 때문**이다(AOSP `ConnectivityService.listenForNetwork`). 즉 판정이 맞으려면 다음 전제가 지켜져야 한다.

- 이 앱에 `CHANGE_NETWORK_STATE`가 없어야 한다. 생기면(라이브러리가 끌어오는 경우 포함) Wi-Fi에서도 차단이 걸리고, 전체 드롭 VPN이라 Wi-Fi까지 막힌다.
- 다른 앱이 셀룰러를 포그라운드로 요청하고 있으면 Wi-Fi에서도 셀룰러가 '연결됨'으로 보일 수 있다.

전제에 기대지 않으려면 자기 앱을 VPN에서 제외(`addDisallowedApplication(packageName)`)한 뒤 `registerDefaultNetworkCallback()`으로 "실제 기본 망이 셀룰러인가"를 보면 된다(9절 R5).

---

### 2-3. 백그라운드 감시 — 상시 Foreground Service + 적응형 폴링

**결정:** `specialUse` 타입 FGS를 상주시키고, 코루틴 루프에서 잔량에 따라 폴링 주기를 조절한다.

| 오늘 잔량 | 폴링 주기 |
|---|---|
| > 50% | 5분 |
| 20 ~ 50% | 2분 |
| < 20% | 30초 |
| 이미 차단 중 | 5분 (해제 조건만 감시) |

**대안 검토**

- `WorkManager` 주기 작업 — 최소 15분 간격이고 Doze에서 더 지연된다. LTE에서 15분이면 수백 MB가 새어 나갈 수 있어 80MB 예산 앱에는 **부적합**.
- `AlarmManager.setExactAndAllowWhileIdle` — Doze 중 호출 빈도 제한이 있어 정확한 주기를 보장하지 못한다.
- **상시 FGS (채택)** — 배터리를 쓰지만 폴링 자체가 가벼운 작업이고, 잔량이 넉넉할 땐 5분 간격이라 실측 부담이 작다. 게다가 **상시 알림에 오늘 사용량/잔량을 띄울 수 있어 UX상 오히려 이득**이다. 개인용 앱이라 배터리 최적화 제외를 켜는 것도 부담이 없다.

`BOOT_COMPLETED` 리시버로 부팅 후 자동 재시작하고, 자정 경과를 감지하면 전날 기록을 확정하고 새 날짜 레코드를 생성한다. 앱 업데이트 후에도(`MY_PACKAGE_REPLACED`) 같은 리시버가 다시 띄운다(2026-11-01, 9절 R2).

**FGS는 CPU를 깨워 두지 않는다 (2026-10-31 리뷰).** FGS는 프로세스를 살려 둘 뿐이라, 기기가 잠들면 코루틴 `delay`도 함께 멈춘다. 데이터를 쓰는 동안은 대체로 CPU가 깨어 있어 폴링이 돌지만, 화면을 끈 채 자정을 넘기면 "하루가 끝나기 1초 전" 스냅샷이 늦게 찍혀 그 사이 사용량이 다음 날로 넘어갈 수 있다(Doze 중에는 다른 앱 통신도 대부분 막혀서 오차는 보통 작다). 그래서 하루 한 번인 자정 경계만 `AlarmManager.setExactAndAllowWhileIdle`로 깨운다(`DayBoundaryAlarm`, 2026-11-01). 위에서 폴링용으로 기각한 이유(Doze 중 호출 빈도 제한)는 하루 1회 호출에는 해당하지 않는다(9절 R4).

---

### 2-4. 할당 정책 — `QuotaPolicy` 인터페이스로 두 방식 모두 지원

```kotlin
interface QuotaPolicy {
    fun computeDailyAllowance(cycle: CycleState, date: LocalDate): Long
}
```

**`DynamicRedistributionPolicy` (동적 재분배)**
`(월 총량 − 주기 누적 사용) / 남은 일수`. 매일 재계산되므로 아낀 만큼 자동으로 이후 몫이 늘고, 과하게 쓴 다음 날부터 자동으로 줄어든다. 주기 말에 정확히 소진되도록 수렴한다.

**`FixedWithLedgerPolicy` (고정 할당 + 저축/차용 원장)**
기준 몫은 `월 총량 / 월 일수`로 고정. 남은 양은 **저축(banked)** 에 쌓이고, 초과분은 미래 날짜에서 **차용(borrowed)** 해 원장(Ledger)에 기록한다. "오늘 얼마나 아꼈는지"가 명시적으로 보인다.

두 정책 모두 `CycleState`(주기 시작/끝, 총량, 누적 사용량, 일별 기록, 원장)만 입력으로 받는 **순수 함수**로 작성한다. 부수효과가 없으므로 JUnit 단위 테스트로 윤년·주기 시작일 28일·월말 경계를 전부 검증할 수 있다. 설정 화면에서 런타임 전환하며, 전환 시 원장은 보존한다.

---

### 2-5. 아키텍처 — 단일 모듈 + 레이어 분리 + Hilt / Room / DataStore

멀티모듈은 이 규모에 오버헤드만 크고, 수동 DI는 서비스·워커·ViewModel이 같은 리포지토리를 공유해야 하는 이 앱에서 배선 코드가 지저분해진다. **단일 모듈 안에서 패키지로 레이어를 가르고 Hilt로 그래프를 관리**하는 것이 규모와 학습 목적 양쪽에 맞는다.

```
dev.gudtldn.dataquota
├── DataQuotaApplication.kt          @HiltAndroidApp
├── MainActivity.kt                  (기존 파일 수정)
├── di/                              DatabaseModule, RepositoryModule, EngineModule
├── data/
│   ├── local/
│   │   ├── db/                      Room: Database, DAO, Entity
│   │   └── prefs/                   DataStore: SettingsRepository
│   ├── system/
│   │   ├── NetworkStatsDataSource.kt        NetworkStatsManager 래핑
│   │   ├── ConnectivityMonitor.kt           Wi-Fi/셀룰러 상태 Flow
│   │   └── UsagePermissionChecker.kt
│   └── repository/                  UsageRepository, LedgerRepository 구현
├── domain/
│   ├── model/                       CycleState, TodayStatus, LedgerEntry, BlockDecision
│   ├── policy/                      QuotaPolicy + 두 구현
│   ├── repository/                  리포지토리 인터페이스 (data가 구현)
│   └── usecase/                     GetTodayStatus, EvaluateBlocking, BorrowFromFuture, ...
├── blocking/
│   ├── BlockingEngine.kt            인터페이스
│   ├── vpn/DataQuotaVpnService.kt   + VpnBlockingEngine
│   └── NoopBlockingEngine.kt
├── service/
│   ├── QuotaMonitorService.kt       상시 FGS
│   ├── BootReceiver.kt
│   └── QuotaNotifier.kt
└── ui/
    ├── home/ history/ settings/     각 Screen + ViewModel
    ├── navigation/
    └── theme/                       (기존 Color.kt / Theme.kt / Type.kt 유지)
```

의존 방향은 `ui → domain ← data`. **domain은 Android 프레임워크에 의존하지 않아** 순수 JVM 테스트가 가능하다.

**수정할 기존 파일**

| 파일 | 변경 내용 |
|---|---|
| `gradle/libs.versions.toml` | KSP·Hilt·Room·DataStore·Navigation·Lifecycle 버전 카탈로그 추가 |
| `app/build.gradle.kts` | 플러그인(KSP, Hilt) · 의존성 추가 |
| `app/src/main/AndroidManifest.xml` | 권한, Service, Receiver, Application 등록 |
| `MainActivity.kt` | `@AndroidEntryPoint` + 네비게이션 호스트 |

나머지는 전부 신규 생성.

---

## 3. 데이터 모델

### Room 엔티티

| 엔티티 | 역할 | 주요 필드 |
|---|---|---|
| `UsageSnapshotEntity` | 폴링 원본. 일별 차분의 근거이자 이상 감지용 | `id`, `timestampMs`, `cycleStartMs`, `cumulativeBytes` |
| `DailyUsageEntity` | 일별 확정 기록 | `date`(PK), `usedBytes`, `allowanceBytes`, `carriedInBytes`, `borrowedBytes` |
| `LedgerEntity` | 차용/저축/수동보정 원장 | `id`, `date`, `type`, `bytes`, `memo`, `createdAt` |
| `BlockEventEntity` | 차단 이력 (디버깅·회고용) | `id`, `startedAt`, `endedAt`, `reason`, `engineId` |

**규약**

- 시각은 epoch millis(`Long`), 날짜는 `LocalDate`를 `TypeConverter`로 ISO-8601 문자열(`2026-08-02`)에 매핑
- minSdk 30이라 `java.time`을 desugaring 없이 그대로 사용 가능
- 바이트는 전부 `Long`, 단위는 바이트로 통일. MB/GB 포맷은 UI 레이어에서만
- 스냅샷은 무한정 쌓이므로 주기 종료 시 **일별 최종 스냅샷만 남기고 정리**

### DataStore (Preferences) 설정 항목

`monthlyQuotaBytes`, `cycleStartDay`(1~28), `policyType`, `blockingEnabled`, `whitelistedPackages`, `warnThresholdPercent`, `manualOffsetBytes`, `graceUnblockUntilMs`, `activeEngineId`

> **현재 구현과 다른 점 (2026-10-31):** `policyType`은 정책이 하나라 제거됐다. 원장 타입은 `BORROWED` 하나만 남았고(저축·수동보정 제거), `DailyUsageEntity`의 `carriedInBytes`/`borrowedBytes`는 쓰이지 않아 항상 0이다. 스냅샷 정리는 주기가 바뀔 때 이전 주기만 지운다(일별 최종본만 남기는 정리는 미구현). 2026-11-01에 DB 버전 2로 올리며 `usage_snapshot`에 인덱스를 추가하고 안 쓰는 두 열을 지웠다(9절 R12).

---

## 4. 주요 UseCase

| UseCase | 역할 |
|---|---|
| `GetTodayStatusUseCase` | 오늘 할당/사용/잔량, 주기 진행률, **주기말 예상 소진량**, 차단 여부를 `Flow<TodayStatus>`로 노출 |
| `EvaluateBlockingUseCase` | `(오늘 사용 ≥ 오늘 할당) && 셀룰러 연결 && 차단 활성 && 임시해제 만료`를 판정해 `BlockDecision` 산출 |
| `BorrowFromFutureUseCase(bytes)` | 미래 날짜에서 끌어오기. 남은 일수 × 최소 보장량을 침범하지 않는지 검증 후 원장 기록 |
| `RedistributeTodayRemainderUseCase` | 오늘 남은 몫을 남은 날짜에 균등 분배 |
| `TemporaryUnblockUseCase(minutes)` | 긴급 시 15/30/60분 한시 해제. 만료 시각을 설정에 저장하고 서비스가 자동 복구 |

> **현재 구현과 다른 점 (2026-10-31):** `RedistributeTodayRemainderUseCase`는 제거됐다(아낀 몫은 자정 재계산에서 자동으로 분배된다). 지난 날의 사용량을 확정하는 `ConfirmPastDaysUseCase`가 추가됐다. `GetTodayStatusUseCase`는 정적 함수 `computeStatus`와 주기 상태를 모으는 `observeCycle`만 남겼다(쓰이지 않던 `invoke`는 2026-11-01에 삭제, 9절 R10).

---

## 5. UI 구성 (Compose + Material 3)

**홈**
오늘 사용량 원형 게이지(사용/할당), 잔량, 주기 진행 바, 상태 배지(정상/경고/차단), 빠른 액션 3종(차용 · 재분배 · 임시해제)

**히스토리**
일별 막대 그래프(Canvas로 직접 그림 — 차트 라이브러리 불필요), 원장 타임라인

**설정**
월 총량, 주기 시작일, 정책 선택, 화이트리스트 앱 선택기, **권한 상태 카드**(사용정보 접근 / VPN 동의 / 배터리 최적화 제외 / 알림 권한을 한 곳에서 점검·이동), 수동 보정, 차단 엔진 선택

`navigation-compose` 3탭 + `ViewModel` + `StateFlow` + `collectAsStateWithLifecycle` 조합. 앱 개발이 처음인 만큼 여기서 안드로이드 상태 관리 관용구를 익힌다.

> **현재 구현 (2026-10-31):** 홈·설정 두 화면이다(히스토리는 이번 버전에서 제외). 권한 안내 카드는 홈 화면에 있고 사용정보 접근·VPN 동의·알림 세 가지만 다룬다. 배터리 최적화 제외 카드는 없으므로 실기기에서는 7절의 `deviceidle whitelist` 명령으로 대신한다. 화면 명세는 FeatureSpec F9.

---

## 6. 구현 단계

각 Phase 끝에서 실기기 설치·동작 확인을 한다.

### Phase 0 — 빌드 기반 ✅ **완료 (2026-08-03 실측)**

더미 Room DB(`ProbeDatabase`) + Hilt 모듈 + `MainActivity` 주입 지점을 만들어 KSP 코드 생성을 end-to-end로 검증했다. 검증 후 프로브는 삭제하고 빌드 설정만 남겼다.

**결과: built-in Kotlin을 유지한 채 Hilt·Room 사용 가능.** 계획했던 폴백(`kotlin-android` 명시 적용)은 **불필요했다.**

**터진 문제와 해법**

첫 빌드는 실패했다. 다만 원인은 예상과 달랐다 — KSP 플러그인 자체는 정상 적용되며, 문제는 KSP가 생성 소스 디렉토리를 `kotlin.sourceSets`에 등록하는데 AGP 9가 그 DSL 사용을 막는 것이었다.

```
Using kotlin.sourceSets DSL to add Kotlin sources is not allowed with built-in Kotlin.
Kotlin source set 'debug' contains: [app\build\generated\ksp\debug\kotlin, ...\ksp\debug\java]
```

`gradle.properties`에 한 줄로 해결된다:

```properties
android.disallowKotlinSourceSets=false
```

**버전 선택 — 최신 버전이 오답인 지점**

KSP는 버전 체계가 둘로 갈려 있다. Maven 최신은 `2.3.10`이지만 이는 **Kotlin 2.3용 신 체계**이고, 이 프로젝트는 Kotlin 2.2.10이므로 구 체계 `<kotlin>-<ksp>` 형식을 써야 한다. 아무 생각 없이 최신을 골랐다면 바로 깨졌다.

| 라이브러리 | 확정 버전 | 비고 |
|---|---|---|
| KSP | `2.2.10-2.0.2` | ⚠️ 최신 `2.3.10` 아님. Kotlin 버전과 정확히 매칭 |
| Hilt | `2.60.1` | 최신 |
| Room | `2.8.4` | 최신. Kotlin codegen |

**검증된 증거**

- `:app:assembleDebug` 성공, `:app:testDebugUnitTest` 성공(`kspDebugUnitTestKotlin` 포함) → Phase 2의 JUnit 파이프라인도 확보
- 실행 태스크: `kspDebugKotlin`, `hiltCollectClassesDebug`, `hiltAggregateDepsDebug`, `hiltJavaCompileDebug`, `transformDebugClassesWithAsm`
- 생성물 실물 확인: `ProbeDao_Impl.kt` / `ProbeDatabase_Impl.kt`(Room), `DaggerDataQuotaApplication_HiltComponents_SingletonC.java` / `Hilt_MainActivity.java` / `ProbeModule_Provide*Factory.java`(Hilt)
- **configuration cache와도 호환** (`Configuration cache entry stored` / `reused`)

**Phase 0에서 확정된 파일**

| 파일 | 내용 |
|---|---|
| `gradle/libs.versions.toml` | KSP·Hilt·Room 버전 + 라이브러리·플러그인 alias |
| `app/build.gradle.kts` | `alias(libs.plugins.ksp)`, `alias(libs.plugins.hilt)` + 의존성 4개 |
| `gradle.properties` | `android.disallowKotlinSourceSets=false` |
| `AndroidManifest.xml` | `android:name=".DataQuotaApplication"` |
| `DataQuotaApplication.kt` | `@HiltAndroidApp` (신규) |
| `MainActivity.kt` | `@AndroidEntryPoint` 추가 |

**남은 작업:** DataStore·Navigation·Lifecycle 의존성은 아직 추가하지 않았다. Phase 1에서 필요할 때 넣는다 — 검증의 핵심이었던 KSP 경로는 이미 확보됐다.

**2026-10-31 갱신 — 위 해법은 이제 필요 없다**

KSP 2.3.x(신 체계)는 built-in Kotlin을 감지하면 생성 소스를 `kotlin.sourceSets`가 아니라 AGP Variant API(`addGeneratedSourceDirectory`)로 등록한다. 그래서 `android.disallowKotlinSourceSets=false` 없이도 구성·코드 생성·단위 테스트가 모두 통과해 설정을 지웠다(KSP 2.3.11·2.3.12·2.3.13에서 확인). 별도 실험에서는 KSP 2.3.12가 Kotlin 2.2.10에서도 이 설정 없이 동작했으므로, 위 "버전 선택" 판단도 지금 기준으로는 맞지 않는다. AGP는 이 설정을 쓰면 빌드마다 "experimental" 경고를 냈다.

함께 바꾼 것(커밋 `89ed5b6`~`f393db7`):

| 항목 | 변경과 이유 |
|---|---|
| Room 스키마 내보내기 | `ksp { arg("room.schemaLocation", …) }` → Room Gradle 플러그인 `room { schemaDirectory(…) }`. KSP 인자로 넘기면 Gradle이 폴더를 태스크 입력으로 추적하지 않아, `app/schemas`를 지우고 다시 빌드해도 `kspDebugKotlin`이 UP-TO-DATE로 건너뛰어 스키마가 되살아나지 않았다. 플러그인은 `copyRoomSchemas`로 복구하며 기존 `1.json`은 바이트 단위로 같다 |
| `BIND_VPN_SERVICE` uses-permission 삭제 | 시스템 전용 권한이라 lint 오류였고, 이 때문에 `./gradlew build`가 실패했다. VPN 서비스의 `android:permission`에만 둔다 |
| `gradlew` 실행 권한 | Windows에서 100644로 커밋되어 macOS·Linux·CI에서 `./gradlew`가 Permission denied였다 |
| `.gitattributes` 추가 | 래퍼 스크립트 줄바꿈 고정(`gradlew`는 LF, `*.bat`은 CRLF로 체크아웃). Gradle 9.8의 `wrapper` 태스크가 `gradlew.bat`을 CRLF로 다시 쓰기 때문 |
| 버전 | AGP 9.5.0, Gradle 9.8.2, Kotlin 2.4.21, KSP 2.3.13, Compose BOM 2026.09.00, core-ktx 1.19.1, Room 2.8.5, DataStore 1.3.0 |

### Phase 1 — 측정 파이프라인 ✅ **완료 (2026-09-06)**

`NetworkStatsDataSource`, `UsagePermissionChecker`, Room 스냅샷 적재(`UsageSnapshotEntity`/`DailyUsageEntity`/`LedgerEntity`/`BlockEventEntity` 4종 + `Converters` + `DataQuotaDatabase`), `SettingsRepository`(DataStore, 설정 항목 9종), `UsageRepositoryImpl`/`LedgerRepositoryImpl`. `QuotaMonitorService`(FGS) + `BootReceiver`는 생명주기·알림 골격만 — 적응형 폴링 루프(5분/2분/30초)와 자정 경과 감지는 실기기 장기 관찰이 필요해 `TODO`로 남겨뒀다.

→ **2026-10-04 완성.** 감시 한 주기(`MonitorTick`: 측정·지난 날 확정·판정·엔진 제어)와 루프(`QuotaMonitor`: 적응형 대기, 연결·설정이 바뀌면 즉시 깨움)로 구현했다(`d5c63c0`, `31fd743`). 동작 규칙은 FeatureSpec F6.

### Phase 2 — 도메인 정책 ✅ **완료 (2026-09-06)**

`CycleCalculator`(계획서에 없던 추가 — 주기 경계 계산을 두 정책이 공유), `CycleState`/`DailyRecord`/`LedgerEntry`/`TodayStatus`/`BlockDecision`, 두 `QuotaPolicy` 구현, UseCase 5종(`GetTodayStatus`/`EvaluateBlocking`/`BorrowFromFuture`/`RedistributeTodayRemainder`/`TemporaryUnblock`).

**JUnit 47종 전부 통과** (`CycleCalculator` 11, `DynamicRedistributionPolicy` 6, `FixedWithLedgerPolicy` 7, `usecase` 20, 템플릿 1). 윤년(2028-02-29)·시작일 28일·월 길이 28~31일·경계값(정확히 소진)까지 검증됨.

→ **2026-10-03 변경.** 정책을 동적 재분배 하나로 통일하고 차용을 "오늘 한도만 올리기"로 다시 정의했다(`f740445`). `FixedWithLedgerPolicy`와 `RedistributeTodayRemainderUseCase`는 제거, `ConfirmPastDaysUseCase`는 추가. 단위 테스트는 감시 주기·알림·화면 상태까지 포함해 126개다(2026-10-31).

### Phase 3 — 차단 엔진 ✅ **완료 + 에뮬레이터 실측 (2026-09-06)**

`DataQuotaVpnService`(tun 드롭) + `VpnBlockingEngine`, `ConnectivityMonitor`(Wi-Fi/셀룰러 독립 관찰). 화이트리스트는 `SettingsRepository.whitelistedPackages`를 읽어 반영하나, "언제 차단을 켤지" 자동 판단(모니터링 루프 연동)은 Phase 1의 `QuotaMonitorService` 폴링 루프가 완성되는 시점으로 미룸.

**실기기 대신 에뮬레이터로 핵심 리스크를 실측 해소했다** — 자세한 과정은 아래 8-1절. 인스트루먼트 테스트(`VpnBlockingEngineInstrumentedTest`)가 **차단 시 인터넷 연결 실패 / 해제 시 복구**를 실제로 확인했다.
검증: `./gradlew connectedDebugAndroidTest` (Android 16 google_apis_playstore x86_64 AVD).

→ 감시 루프 연동은 2026-10-04에 끝났다. 시작/중지 요청 순서가 뒤집혀 차단이 안 풀리던 문제는 요청을 한 줄로 처리하게 고쳤다(`ac1e479`).

### Phase 4 — 본 UI ✅ **완료 (2026-10-13, 범위 조정)**

계획: 홈/히스토리/설정 3화면, 네비게이션, 권한 상태 카드.

결과: 홈 화면(게이지·배지·주기 요약·미리 빌리기·임시 해제·권한 안내 카드), 설정 화면(입력 검증, 차단 스위치, 차단 제외 앱 선택), 경고·차단 알림(`952ed94`, `b911a6a`, `a8d210d`). 히스토리 화면은 이번 버전에서 제외했다. 에뮬레이터에서 화면과 동작을 확인했다.

### Phase 5 — 조정 기능 ✅ **완료 (범위 축소)**

계획: 차용·재분배·저축 원장, 임시 해제, 히스토리 그래프.

결과: 미리 빌리기(차용)와 임시 해제는 홈 화면에 들어갔고, 수동 보정은 설정 화면에서 입력한다. 재분배·저축 원장은 동적 정책으로 통일하면서 없어졌고(자정 재계산이 대신한다), 히스토리 그래프는 제외했다.

### Phase 6 — 선택 확장

Shizuku 엔진(`ShizukuBlockingEngine`)으로 실제 데이터 OFF, 홈 위젯, 빠른 설정 타일.

### 다음 단계 (2026-10-31)

1. ~~리뷰 후속 R1~R13~~ — 2026-11-01 반영 (9-4절)
2. 에뮬레이터에서 `./gradlew connectedDebugAndroidTest` — VPN 차단 테스트와 새 DB 마이그레이션 테스트
3. 실기기에 설치하고 7절 체크리스트 확인. 특히 리뷰에서 나온 9~12번

---

## 7. 검증 방법

### 단위 테스트

`app/src/test/java/dev/gudtldn/dataquota/` — `QuotaPolicy` 두 구현의 계산 정확성, 주기 경계 계산, 원장 정합성. 순수 JVM이라 실기기 없이 빠르게 돈다. Phase 0에서 KSP를 켠 상태로도 파이프라인이 도는 것을 확인했다.

```powershell
$env:JAVA_HOME = "C:\Users\gudtl\AppData\Local\Programs\Android Studio\jbr"
.\gradlew.bat :app:testDebugUnitTest
```

### 실기기 수동 검증 (무선 디버깅 연결)

```bash
# 권한 즉시 부여 (설정 앱 왕복 없이)
adb shell appops set dev.gudtldn.dataquota GET_USAGE_STATS allow
adb shell dumpsys deviceidle whitelist +dev.gudtldn.dataquota

# 시스템 집계와 앱 계산값 대조
adb shell dumpsys netstats detail

# VPN 상태 확인
adb shell dumpsys connectivity
```

### 시나리오 체크리스트

1. 월 총량을 10MB로 설정 → 유튜브 재생 → 1분 내 자동 차단
2. 차단 중 Wi-Fi 연결 → VPN 자동 해제 → 정상 통신
3. 화이트리스트에 넣은 앱은 차단 중에도 통신 성공
4. 임시 해제 15분 → 만료 후 자동 재차단
5. 기기 재부팅 → 서비스 자동 복구, 차단 상태 유지
6. 앱 계산 누적량 vs 시스템 설정의 데이터 사용량 → 오차 5% 이내
7. 자정 경과 → 전날 확정, 새 할당량 산출 (기기 시각을 다음 날로 바꿔 확인)
8. ~~정책 전환(동적 ↔ 고정) 시 원장 보존 및 할당량 재계산~~ — 정책이 하나로 통일되어 해당 없음
9. 개발자 옵션 '모바일 데이터 항상 활성화'를 켠 채 Wi-Fi 연결 → 한도를 넘겨도 Wi-Fi 통신 정상 (9절 R5)
10. 앱 업데이트(`adb install -r`) 후 앱을 열지 않음 → 상시 알림과 차단이 되살아나는지 (R2)
11. 화면을 끈 채 자정 넘기기 → 다음 날 확정값을 `dumpsys netstats`와 대조하고, `adb shell dumpsys alarm`에 23:59:59 알람이 걸려 있는지 확인 (R4)
12. 차단 중 다른 VPN 앱 켜기 → 차단이 풀리고 "VPN 동의가 필요합니다" 안내가 뜨는지

---

## 8. 알려진 리스크

### 8-1. 에뮬레이터 구축과 "VPN 동의 다이얼로그가 뜨자마자 사라지는" 문제 (2026-09-06)

실기기가 없어 에뮬레이터로 대체했다. `cmdline-tools`가 매우 최근에 `sdkmanager`를 폐기하고 신규 "Android CLI"(`android` 바이너리)로 전환된 상태라(`android sdk install`/`android emulator create`), 구버전 문서의 `sdkmanager "system-images;..."` 명령이 그대로 안 먹혔다 — `android emulator create <프로필>`(예: `medium_phone`)이 시스템 이미지까지 알아서 받아온다는 걸 실측으로 확인. 결과물: Android 16 `google_apis_playstore` x86_64 AVD.

**막혔던 지점:** `VpnService.prepare()`가 반환한 동의 Intent를 `Context.startActivity() + FLAG_ACTIVITY_NEW_TASK`로 실행하면, 로그상 프로세스는 뜨고(EGL 초기화까지 확인) `ActivityTaskManager: START ... result code=0`도 찍히는데 **`ActivityManager: Displayed` 로그가 끝내 안 찍히고 화면은 계속 launcher였다.** UiAutomator로 200ms 간격 10회를 재보고 `vpndialogsObjs=0`이 한 번도 안 바뀐 것으로 확정했다 — 즉 렌더링 자체가 안 됨.

**원인:** 이 동의 다이얼로그는 투명 테마 Activity다. 최신 Android의 백그라운드 활동 시작(BAL) 제한이 "포그라운드 Activity 없이 새 태스크로 뜨는 투명 Activity"를 렌더링 전에 정리해버린다 — Application Context에서 `NEW_TASK`로 띄우는 방식 자체가 이 제한에 걸린다.

**해법:** `androidx.test.core.app.ActivityScenario`로 실제 포그라운드 Activity(`MainActivity`)를 먼저 띄운 뒤, 그 Activity 인스턴스에서 `startActivityForResult()`(NEW_TASK 없이, 같은 태스크 위에)로 동의 Intent를 실행한다. 이러면 투명 다이얼로그가 그 위에 정상적으로 뜬다. `VpnBlockingEngineInstrumentedTest.kt`에 그대로 반영돼 있다.

**부수적으로 겪은 것:** 테스트+에뮬레이터+백그라운드 워처 스크립트를 동시에 여러 개 띄웠다가 시스템 메모리 부족으로 전부(에뮬레이터 포함) 강제 종료된 적이 있다. 이후로는 무거운 작업(빌드/테스트, 에뮬레이터 부팅, 외부 폴링 스크립트)을 동시에 여러 개 돌리지 않고 순차적으로 진행했다.

### 8-2. 해소된 리스크

| 리스크 | 결과 |
|---|---|
| AGP 9 built-in Kotlin + KSP 호환성 | ✅ **해소.** 실제로 빌드가 깨졌으나 `android.disallowKotlinSourceSets=false` 한 줄로 해결. `kotlin-android` 폴백 불필요 → 2026-10-31: KSP 2.3.x에서는 이 설정 없이 동작해 제거 |
| KSP/Hilt/Room 버전 조합 | ✅ **확정.** `2.2.10-2.0.2` / `2.60.1` / `2.8.4`로 코드 생성·컴파일·단위테스트 전부 통과 → 2026-10-31: `2.3.13` / `2.60.1` / `2.8.5`(Kotlin 2.4.21) |
| targetSdk 37은 미래 API 레벨 | ✅ **해소.** `android-37.0` jar를 직접 검사한 결과 계획이 전제한 API가 전부 존재하고 시그니처 일치 — `querySummaryForDevice(int, String, long, long)` → `NetworkStats$Bucket`, `VpnService.Builder`의 `addAddress`·`addRoute`·`addDisallowedApplication`·`setBlocking`·`setMetered`·`establish`, `FOREGROUND_SERVICE_TYPE_SPECIAL_USE = 1073741824` |
| **VPN 드롭이 실제로 통신을 막는지** (가장 큰 리스크였음) | ✅ **해소 (에뮬레이터 실측, 2026-09-06).** `VpnBlockingEngineInstrumentedTest`가 차단 전 인터넷 연결 성공 → `setBlocked(true)` 후 연결 실패 → `setBlocked(false)` 후 연결 복구를 전부 확인. 8-1절 참고 |
| Hilt 런타임 배선 | ✅ **해소 (테스트 프로세스 기준).** 인스트루먼트 테스트가 실행되며 `@AndroidEntryPoint`/`@HiltAndroidApp` 그래프가 실제로 도는 것을 확인 (단, 전체 앱 UI 흐름에서의 배선은 Phase 4에서 재확인) |

### 8-3. 남은 리스크

| 리스크 | 대응 | 검증 시점 |
|---|---|---|
| NetworkStatsManager 실측값의 정확도(실제 통신사 청구량과 일치 여부) | 에뮬레이터는 가상 모뎀이라 진짜 셀룰러 트래픽이 없어 검증 불가. 시스템 설정 표시값 및 `dumpsys netstats`와 대조 | 실기기 확보 후 |
| 시스템 집계와 통신사 과금 불일치 | 설정에 수동 보정값(offset) 제공 | Phase 4 |
| `QuotaMonitorService`의 적응형 폴링 루프(시간 기반 동작) | 루프는 구현됨(2026-10-04). 남은 걱정은 Doze 중 타이머 지연과 자정 확정 시점(9절 R4) | 실기기 장기 관찰 |
| VPN 차단 시 앱들이 "연결됨"으로 오인해 재시도 폭주 | 차단 중임을 상시 알림에 명확히 표시. 필요 시 화이트리스트로 개별 완화 | Phase 4 |
| 다른 VPN 앱과 동시 사용 불가 | 알려진 제약. Shizuku 엔진(Phase 6)이 대안 | — |
| 상시 FGS 배터리 소모 | 적응형 폴링 + 배터리 최적화 제외로 완화(앱 안 안내는 없어 7절 `deviceidle whitelist` 명령으로 제외). 차단할 수 없는 상태의 30초 폴링은 줄인다(9절 R6). 실사용 후 주기 재조정 | 실기기 실사용 |
| 재부팅·업데이트 후 서비스 자동 복구 | `BootReceiver`가 두 경우 모두 처리(업데이트 후 복구는 2026-11-01 추가, 9절 R2). 실제 재부팅 검증은 에뮬레이터 cold boot로는 실기기와 완전히 같지 않음 | 실기기 확보 후 |
| Always-on VPN 설정 | ✅ 매니페스트로 선택 자체를 막았다(9절 R1, 2-2절) | 실기기 설정 화면에서 확인 |
| 차단 엔진 실패가 드러나지 않음 | ✅ 엔진이 터널 수립 결과를 기다리고, 실패하면 엔진 실패로 알린다(9절 R3) | — |

---

## 9. 코드 리뷰 (2026-10-31)

**대상:** `main...ccr-f1ce7b1b-l6w51a` — feature 브랜치 18커밋(`a5f75ab`~`a8d210d`)과 빌드 갱신 6커밋(`89ed5b6`~`f393db7`). 자동 리뷰가 낸 후보를 코드·AOSP 소스·공식 문서로 하나씩 확인해 맞는 것만 남겼다. 실기기·에뮬레이터 실행 없이 정적으로 확인한 결과다.

### 9-1. 바로 반영한 것

`./gradlew build`가 lint 오류(`BIND_VPN_SERVICE`) 때문에 실패하던 상태를 고쳤다. 내용은 6절 Phase 0의 "2026-10-31 갱신" 표에 있다.

### 9-2. 후속 작업

| ID | 심각도 | 위치 | 문제 | 대책 |
|---|---|---|---|---|
| R1 | 중 | `AndroidManifest.xml` VPN 서비스, `DataQuotaVpnService.kt:61-69` | Always-on VPN을 켜면 평소(터널 없음)에 닫을 수 없는 "연결 실패" 알림이 뜨고, 'VPN 없는 연결 차단'까지 켜면 평소에도 모든 통신이 막힌다. 시스템이 보내는 `android.net.VpnService` 시작 요청은 명령 처리 `when`에 분기가 없어 무시된다 | VPN 서비스에 `<meta-data android:name="android.net.VpnService.SUPPORTS_ALWAYS_ON" android:value="false" />` |
| R2 | 중 | `BootReceiver.kt:12`, 매니페스트 리시버 | 앱을 업데이트하면 프로세스와 함께 감시 서비스와 VPN이 꺼지는데, 다시 켜는 건 부팅과 앱 실행뿐이다. `adb install -r` 뒤 앱을 열지 않으면 차단이 풀린 채로 남는다 | 리시버에 `MY_PACKAGE_REPLACED` 추가. 이 브로드캐스트는 백그라운드 FGS 시작 제한의 예외다 |
| R3 | 중하 | `VpnBlockingEngine.kt:41-44`, `MonitorTick.kt:169-170` | `setBlocked(true)`가 `startService` 호출만으로 성공을 돌려줘, 터널 수립(`establish`)이 실패해도 "차단했습니다" 알림과 "차단 중" 표시가 나간다. 서비스의 `lastError`는 아무도 읽지 않아 `ENGINE_FAILURE`도 뜨지 않는다. 동의 확인 직후 다른 VPN이 자리를 가져가는 정도로 드물지만, 앱 목적상 상태가 거짓이 된다 | `setBlocked(true)`가 상태가 차단 중이 되거나 `lastError`가 생길 때까지(타임아웃 포함) 기다리게 하거나, 다음 주기에 `lastError`를 `ENGINE_FAILURE`로 보고 |
| R4 | 중하 | `QuotaMonitor.kt:53`, `MonitorTick.kt:195-203` | FGS는 CPU를 깨워 두지 않아 기기가 잠든 동안 코루틴 대기가 멈춘다. 화면을 끈 채 자정을 넘기면 마지막 스냅샷이 늦게 찍혀 그 사이 사용량이 다음 날로 넘어갈 수 있다(2-3절) | 자정 경계만 `setExactAndAllowWhileIdle` 알람으로 깨우기(사이드로드라 `USE_EXACT_ALARM` 부담 없음). 7절 시나리오 11로 실측 |
| R5 | 하 | `ConnectivityMonitor.kt:29-35` | Wi-Fi 예외가 "권한 없는 앱의 listen에는 FOREGROUND가 붙는다"는 플랫폼 규칙에 기댄다(2-2절). `CHANGE_NETWORK_STATE`가 생기거나 다른 앱이 셀룰러를 포그라운드로 요청하면 Wi-Fi에서도 차단되어 Wi-Fi까지 막힌다 | 전제를 코드 주석에 남기기. 근본적으로는 자기 앱을 VPN에서 빼고 `registerDefaultNetworkCallback()`으로 판정 |
| R6 | 하 | `PollingPolicy.kt:24-33`, `MonitorTick.kt:105-110` | 차단 기능을 껐거나 VPN 동의가 없어 차단할 수 없는데도, 한도를 넘으면 자정까지 30초마다 측정한다 | 판정 이유가 `BLOCKING_DISABLED`이거나 문제가 `VPN_CONSENT_REQUIRED`이면 5분 |
| R7 | 하 | `SettingsViewModel.kt:111-117` | 차단 제외 앱을 빠르게 연달아 고르면 두 번째 저장이 옛 목록을 기준으로 해서 첫 선택이 사라진다 | DataStore `edit {}` 안에서 읽고 고쳐 쓰기 |
| R8 | 하 | `HomeScreen.kt:77-81` | 주석은 "두 번 거부했을 때만"인데, 코드는 첫 거부에도 바로 알림 설정 화면을 연다 | `shouldShowRequestPermissionRationale`로 영구 거부일 때만 이동 |
| R9 | 하 | `UsagePermissionChecker.kt:20-27` | `unsafeCheckOpNoThrow`는 API 36에서 deprecated(컴파일 경고). `MODE_DEFAULT`(예: `pm grant`로 부여)를 '권한 없음'으로 본다. 2-1절의 `adb appops set`은 `MODE_ALLOWED`라 영향 없다 | `checkOpNoThrow`(API 19+)로 바꾸고, `MODE_DEFAULT`면 `checkSelfPermission(PACKAGE_USAGE_STATS)`로 판정 |
| R10 | 정리 | 여러 곳 | 호출되지 않는 코드: `GetTodayStatusUseCase.invoke`(인스턴스 자체는 `observeCycle`로 쓰인다 — 처음 리뷰에서 "주입만 됐다"고 잘못 적었다), `UsageSnapshotDao.latest`·`observeBetween`, `SettingsRepository.setMonthlyQuotaBytes`·`setCycleStartDay`, `ConnectivityMonitor.isWifiConnected`. `activeEngineId`는 Shizuku용 예약으로 둔다 | 삭제 |
| R11 | 정리 | `HomeBadge.kt:30`, `QuotaAlertPolicy.kt:69-70` | 경고 판정 공식이 두 곳에 똑같이 있다. 한쪽만 바뀌면 배지와 경고 알림의 기준이 어긋난다 | 함수 하나로 합치기 |
| R12 | 정리 | `UsageSnapshotEntity.kt:11`, `DailyUsageEntity` | `usage_snapshot`에 `(cycleStartMs, timestampMs)` 인덱스가 없다(지금 규모에선 영향 작음). `carriedInBytes`/`borrowedBytes`는 항상 0이다 | 손볼 때는 DB 버전 2 + AutoMigration(`1.json`이 있어 가능). 버전을 안 올리면 이미 설치된 기기에서 앱이 시작할 때 Room이 예외를 던진다 |
| R13 | 정리 | `QuotaMonitorService.kt:44` | lint `InlinedApi`: minSdk 30인데 API 34 상수를 쓴다. 실사용 기기가 Android 14 이상이면 영향 없다 | 경고를 없애려면 `SDK_INT >= 34` 분기 |

이미 명세에 적힌 한계라 새 항목으로 세지 않은 것: 차단 중에 차단 제외 앱을 바꾸면 다음 차단부터 적용된다(FeatureSpec F9·6절).

### 9-3. 확인 후 기각하거나 범위를 좁힌 후보

- "Wi-Fi 연결 중에도 셀룰러가 살아 있으면 차단이 걸려 Wi-Fi까지 막힌다" → 기본 설정에서는 일어나지 않는다. 이 앱에는 `CHANGE_NETWORK_STATE`가 없어 백그라운드 셀룰러가 '끊김'으로 보고된다(합쳐진 매니페스트와 AOSP 소스로 확인). 전제에 기대므로 R5로 낮춰 남겼다.
- "인덱스는 스키마 버전 1이라 마이그레이션 없이 추가할 수 있다" → 틀렸다. 설치된 v1 DB가 있으면 identity hash가 달라져 Room이 시작할 때 예외를 던진다. R12에 반영했다.
- "Doze 중 30초 폴링이 멈춰 한도를 넘겨도 차단이 안 된다" → 데이터가 오가는 동안은 대체로 CPU가 깨어 있어 폴링이 돈다. 실제로 영향이 큰 쪽은 자정 경계라 R4로 범위를 좁혔다.

### 9-4. 후속 작업 반영 (2026-11-01)

| ID | 반영 내용 | 검증 |
|---|---|---|
| R1 | VPN 서비스에 `SUPPORTS_ALWAYS_ON=false` | 합쳐진 매니페스트에서 확인 |
| R2 | `BootReceiver`가 `MY_PACKAGE_REPLACED`도 처리 | 합쳐진 매니페스트에서 확인. 실기기 시나리오 10 |
| R3 | `VpnBlockingEngine.setBlocked(true)`가 상태가 차단 중으로 바뀔 때까지(최대 5초) 기다리고, 오류나 시간 초과면 실패를 돌려준다 → 감시 루프가 `ENGINE_FAILURE`로 알린다 | 단위 테스트 3개(`VpnBlockingEngineTest`) |
| R4 | `DayBoundaryAlarm`이 매일 23:59:59에 정확한 알람(`setExactAndAllowWhileIdle`)으로 루프를 깨우고, `DayBoundaryReceiver`가 30초 wakelock을 잡는다. 권한 `USE_EXACT_ALARM`(API 32 이하는 `SCHEDULE_EXACT_ALARM`), `WAKE_LOCK` | 알람 시각 단위 테스트 2개. 실기기 시나리오 11 |
| R5 | `ConnectivityMonitor` 주석에 전제(`CHANGE_NETWORK_STATE` 없음)를 적었다. 판정 방식은 그대로 둔다 — 자기 앱을 VPN에서 빼면 같은 프로세스에서 "차단되는지"를 확인하는 `VpnBlockingEngineInstrumentedTest`가 VPN을 우회해 검증이 깨지기 때문이다 | 합쳐진 매니페스트에 `CHANGE_NETWORK_STATE` 없음 확인 |
| R6 | `PollingPolicy`에 `canBlock`: 차단 기능이 꺼졌거나 VPN 동의가 없는데 이미 한도를 넘었으면 5분. 한도 전에는 경고 알림 때문에 평소대로 | 단위 테스트 5개(정책 2, `MonitorTick` 3) |
| R7 | `SettingsRepository.toggleWhitelistedPackage`가 한 번의 `edit` 안에서 읽고 쓴다. 화면은 저장된 목록을 구독한다 | 빌드 |
| R8 | 영구 거부(`shouldShowRequestPermissionRationale`가 false)일 때만 알림 설정 화면으로 보낸다 | 빌드·lint |
| R9 | `checkOpNoThrow`로 교체, `MODE_DEFAULT`면 `checkSelfPermission`으로 판정 | 컴파일 경고 0 |
| R10 | `GetTodayStatusUseCase.invoke`, `UsageSnapshotDao.latest`·`observeBetween`, `ConnectivityMonitor.isWifiConnected`, 쓰이지 않던 설정 setter 4개(`setMonthlyQuotaBytes`·`setCycleStartDay`·`setWarnThresholdPercent`·`setManualOffsetBytes`) 삭제. `activeEngineId`는 유지 | 빌드 |
| R11 | `TodayStatus.hasReachedWarning` 하나로 합쳐 배지와 경고 알림이 같이 쓴다 | 기존 배지·알림 테스트 통과 |
| R12 | DB 버전 2: 인덱스 추가, 두 열 삭제, `AutoMigration(1 → 2)` | 생성된 마이그레이션 SQL을 SQLite에서 v1 DB에 적용 → 결과가 `2.json` 스키마와 같고 데이터 보존. 인스트루먼트 테스트 `DataQuotaDatabaseMigrationTest` 추가(에뮬레이터에서 실행 필요) |
| R13 | Android 14 미만에서는 타입 없이 `startForeground` | lint `InlinedApi` 0 |

결과: `./gradlew clean build assembleDebugAndroidTest` 통과 — lint 오류 0(경고 8개는 템플릿 잔재), 단위 테스트 136개, 컴파일 경고 0.
