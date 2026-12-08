package dev.gudtldn.dataquota.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gudtldn.dataquota.domain.model.TodayStatus
import dev.gudtldn.dataquota.ui.theme.DataQuotaTheme
import dev.gudtldn.dataquota.util.ByteFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 임시 해제로 고를 수 있는 시간(분)입니다. */
private val GRACE_MINUTE_OPTIONS = listOf(15, 30, 60)

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)

/** 홈 화면입니다. 상태를 모으고 시스템 화면(권한, VPN 동의)을 여는 일만 하고, 그리는 일은 [HomeContent]에 맡깁니다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    vpnConsentRequested: Boolean = false,
    onVpnConsentRequestHandled: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showBorrowSheet by rememberSaveable { mutableStateOf(false) }
    var showGraceSheet by rememberSaveable { mutableStateOf(false) }

    // 설정 화면에서 권한을 바꾸고 돌아온 경우를 반영하려고 화면이 다시 보일 때마다 확인합니다.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val vpnConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onVpnConsentResult()
    }
    // "차단이 풀렸습니다" 알림을 눌러 들어오면 허용 창을 바로 띄웁니다. 한 번 처리하면 다시 띄우지 않습니다.
    LaunchedEffect(vpnConsentRequested) {
        if (vpnConsentRequested) {
            onVpnConsentRequestHandled()
            requestVpnConsent(context, vpnConsentLauncher::launch, viewModel::onVpnConsentResult)
        }
    }
    val activity = LocalActivity.current
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshPermissions()
        // 권한 창이 더 이상 뜨지 않는 상태(두 번 거부)에서만 시스템 알림 설정으로 보냅니다. 거부 직후에도 설명을 보여 줄 수
        // 있는 상태(rationale이 true)라면 방금 한 번 거부한 것이므로 사용자의 선택을 그대로 둡니다.
        // 이 권한 요청은 Android 13 이상에서만 띄우므로(아래 onGrantNotifications) 결과도 13 이상에서만 옵니다.
        val permanentlyDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
        if (!granted && permanentlyDenied) context.startActivity(viewModel.notificationSettingsIntent())
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("DataQuota") },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !isRefreshing) {
                        Icon(Icons.Filled.Refresh, contentDescription = "새로고침")
                    }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "설정") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.padding(innerPadding),
        ) {
            HomeContent(
                state = state,
                onGrantUsageAccess = { context.startActivity(viewModel.usageAccessSettingsIntent()) },
                onGrantVpnConsent = { requestVpnConsent(context, vpnConsentLauncher::launch, viewModel::onVpnConsentResult) },
                onGrantNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.startActivity(viewModel.notificationSettingsIntent())
                    }
                },
                onBorrowClick = { showBorrowSheet = true },
                onGraceClick = { showGraceSheet = true },
                onCancelGrace = viewModel::cancelGrace,
            )
        }
    }

    if (showBorrowSheet) {
        ChoiceSheet(onDismiss = { showBorrowSheet = false }) {
            BorrowSheetContent(
                options = state.borrowOptions,
                onSelect = { bytes ->
                    showBorrowSheet = false
                    viewModel.borrow(bytes)
                },
            )
        }
    }
    if (showGraceSheet) {
        ChoiceSheet(onDismiss = { showGraceSheet = false }) {
            GraceSheetContent(
                onSelect = { minutes ->
                    showGraceSheet = false
                    viewModel.startGrace(minutes)
                },
            )
        }
    }
}

/** VPN 동의 창이 필요하면 띄우고, 이미 동의되어 있으면 상태만 다시 읽습니다. */
private fun requestVpnConsent(context: Context, launch: (Intent) -> Unit, onAlreadyGranted: () -> Unit) {
    val intent = VpnService.prepare(context)
    if (intent != null) launch(intent) else onAlreadyGranted()
}

@Composable
fun HomeContent(
    state: HomeUiState,
    onGrantUsageAccess: () -> Unit,
    onGrantVpnConsent: () -> Unit,
    onGrantNotifications: () -> Unit,
    onBorrowClick: () -> Unit,
    onGraceClick: () -> Unit,
    onCancelGrace: () -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PermissionCards(
            state = state.permissions,
            onGrantUsageAccess = onGrantUsageAccess,
            onGrantVpnConsent = onGrantVpnConsent,
            onGrantNotifications = onGrantNotifications,
            modifier = Modifier.fillMaxWidth(),
        )

        val status = state.status
        if (status == null) {
            WaitingForFirstMeasurement()
            return@Column
        }

        TodayCard(state, status)

        state.graceUntil?.let { graceUntil -> GraceBanner(graceUntil, now, onCancelGrace) }

        // 두 카드의 높이를 맞추려고 Row 높이를 내용 중 큰 쪽에 맞춥니다.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            CycleTile(state, status, Modifier.weight(1f).fillMaxHeight())
            ProjectionTile(state, status, Modifier.weight(1f).fillMaxHeight())
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ActionTile(
                icon = Icons.Filled.AddCircle,
                title = "미리 빌리기",
                subtitle = "이후 날짜 몫을 당겨 씁니다",
                onClick = onBorrowClick,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            if (state.graceUntil != null) {
                ActionTile(
                    icon = Icons.Filled.Close,
                    title = "임시 해제 취소",
                    subtitle = "지금 바로 다시 차단합니다",
                    onClick = onCancelGrace,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    iconTint = DataQuotaTheme.status.grace.accent,
                )
            } else {
                ActionTile(
                    icon = Icons.Filled.PlayArrow,
                    title = "임시 해제",
                    subtitle = "잠시 차단 없이 씁니다",
                    onClick = onGraceClick,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    iconTint = DataQuotaTheme.status.grace.accent,
                )
            }
        }
    }
}

/** 오늘의 상태 배지와 사용량 게이지를 담은 대표 카드입니다. */
@Composable
private fun TodayCard(state: HomeUiState, status: TodayStatus) {
    val color = statusColorOf(state.badge)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("오늘", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = status.date.format(DATE_FORMAT),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(badgeLabel(state.badge), color)
            }
            Spacer(Modifier.height(12.dp))
            UsageGauge(
                usedBytes = status.usedBytes,
                allowanceBytes = status.allowanceBytes,
                remainingBytes = status.remainingBytes,
                color = color.accent,
            )
        }
    }
}

@Composable
private fun CycleTile(state: HomeUiState, status: TodayStatus, modifier: Modifier) {
    StatTile(
        label = "이번 주기",
        value = "${state.cycleDay} / ${state.cycleTotalDays}일",
        caption = "${state.cycleTotalDays - state.cycleDay}일 남음",
        modifier = modifier,
        footer = {
            LinearProgressIndicator(
                progress = { status.cycleProgressPercent },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        },
    )
}

@Composable
private fun ProjectionTile(state: HomeUiState, status: TodayStatus, modifier: Modifier) {
    val quota = state.monthlyQuotaBytes
    val overQuota = quota > 0 && status.projectedCycleEndUsageBytes > quota
    val color = if (overQuota) DataQuotaTheme.status.danger else DataQuotaTheme.status.normal
    StatTile(
        label = "주기 말 예상",
        value = ByteFormatter.format(status.projectedCycleEndUsageBytes),
        caption = if (overQuota) "월 ${ByteFormatter.format(quota)}를 넘어요" else "월 ${ByteFormatter.format(quota)} 중",
        modifier = modifier,
        valueColor = if (overQuota) color.accent else MaterialTheme.colorScheme.onSurface,
        footer = {
            LinearProgressIndicator(
                progress = { if (quota > 0) (status.projectedCycleEndUsageBytes.toFloat() / quota).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = color.accent,
                trackColor = color.accent.copy(alpha = 0.16f),
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        },
    )
}

@Composable
private fun GraceBanner(graceUntil: Instant, now: Instant, onCancel: () -> Unit) {
    val color = DataQuotaTheme.status.grace
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = color.container, contentColor = color.onContainer),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = color.accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text("임시 해제 중", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${GraceText.remaining(graceUntil, now)} · 끝나면 자동으로 다시 차단합니다",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = onCancel) { Text("취소") }
        }
    }
}

@Composable
private fun WaitingForFirstMeasurement() {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 96.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator()
            Text(
                text = "첫 측정을 기다리는 중입니다",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Box(modifier = Modifier.navigationBarsPadding()) { content() }
    }
}

/** 미리 빌리기 시트의 내용입니다. 최소 보장량을 지킬 수 없는 금액은 누를 수 없습니다. */
@Composable
fun BorrowSheetContent(options: List<BorrowOption>, onSelect: (Long) -> Unit) {
    SheetBody(
        title = "미리 빌리기",
        description = "이후 날짜의 몫을 오늘로 가져옵니다. 그만큼 내일부터의 하루 몫이 조금씩 줄어들어요.",
        footnote = if (options.any { !it.allowed }) "흐리게 보이는 금액은 이후 날짜의 최소 보장량을 지킬 수 없어 고를 수 없습니다." else null,
    ) {
        options.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { option ->
                    OptionButton("+${ByteFormatter.format(option.bytes)}", option.allowed, { onSelect(option.bytes) }, Modifier.weight(1f))
                }
            }
        }
    }
}

/** 임시 해제 시트의 내용입니다. */
@Composable
fun GraceSheetContent(onSelect: (Int) -> Unit) {
    SheetBody(
        title = "임시 해제",
        description = "고른 시간 동안은 한도를 넘어도 차단하지 않습니다. 시간이 지나면 자동으로 다시 차단해요.",
        footnote = null,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            GRACE_MINUTE_OPTIONS.forEach { minutes ->
                OptionButton("${minutes}분", true, { onSelect(minutes) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SheetBody(title: String, description: String, footnote: String?, options: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        options()
        footnote?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OptionButton(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    if (enabled) {
        FilledTonalButton(onClick = onClick, modifier = modifier.height(56.dp), shape = MaterialTheme.shapes.medium) {
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    } else {
        OutlinedButton(onClick = onClick, enabled = false, modifier = modifier.height(56.dp), shape = MaterialTheme.shapes.medium) {
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

// ---- 미리보기 ----

private val PreviewNow: Instant = Instant.parse("2027-01-10T03:00:00Z")

private fun previewState(
    usedBytes: Long,
    badge: HomeBadge,
    graceUntil: Instant? = null,
    permissions: PermissionState = PermissionState(),
    projected: Long = 1_650_000_000,
): HomeUiState {
    val allowance = 85_700_000L
    return HomeUiState(
        status = TodayStatus(
            date = LocalDate.of(2027, 1, 10),
            allowanceBytes = allowance,
            usedBytes = usedBytes,
            remainingBytes = allowance - usedBytes,
            cycleProgressPercent = 10f / 31f,
            projectedCycleEndUsageBytes = projected,
            isBlocked = badge == HomeBadge.BLOCKED,
        ),
        badge = badge,
        cycleDay = 10,
        cycleTotalDays = 31,
        monthlyQuotaBytes = 2_400_000_000,
        graceUntil = graceUntil,
        permissions = permissions,
    )
}

@Composable
private fun HomePreviewFrame(state: HomeUiState) {
    DataQuotaTheme {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surface) {
            HomeContent(
                state = state,
                onGrantUsageAccess = {},
                onGrantVpnConsent = {},
                onGrantNotifications = {},
                onBorrowClick = {},
                onGraceClick = {},
                onCancelGrace = {},
                now = PreviewNow,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(name = "정상", showBackground = true, heightDp = 860)
@Composable
private fun HomeNormalPreview() = HomePreviewFrame(previewState(usedBytes = 52_400_000, badge = HomeBadge.NORMAL))

@Preview(name = "경고 + 권한 안내", showBackground = true, heightDp = 860)
@Composable
private fun HomeWarningPreview() = HomePreviewFrame(
    previewState(usedBytes = 74_100_000, badge = HomeBadge.WARNING, permissions = PermissionState(vpnConsent = false)),
)

@Preview(name = "차단 중 (어두운 테마)", showBackground = true, heightDp = 860, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeBlockedDarkPreview() = HomePreviewFrame(
    previewState(usedBytes = 96_200_000, badge = HomeBadge.BLOCKED, projected = 2_820_000_000),
)

@Preview(name = "임시 해제 중", showBackground = true, heightDp = 860)
@Composable
private fun HomeGracePreview() = HomePreviewFrame(
    previewState(usedBytes = 91_000_000, badge = HomeBadge.GRACE, graceUntil = PreviewNow.plusSeconds(23 * 60)),
)

@Preview(name = "미리 빌리기 시트", showBackground = true)
@Composable
private fun BorrowSheetPreview() {
    DataQuotaTheme {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Box(Modifier.padding(top = 24.dp)) {
                BorrowSheetContent(
                    options = listOf(
                        BorrowOption(10_000_000, true),
                        BorrowOption(30_000_000, true),
                        BorrowOption(50_000_000, true),
                        BorrowOption(100_000_000, false),
                    ),
                    onSelect = {},
                )
            }
        }
    }
}
