package dev.gudtldn.dataquota.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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

/** 임시 해제로 고를 수 있는 시간(분)입니다. */
private val GRACE_MINUTE_OPTIONS = listOf(15, 30, 60)

/** 홈 화면입니다. 상태를 모으고 시스템 화면(권한, VPN 동의)을 여는 일만 하고, 그리는 일은 [HomeContent]에 맡깁니다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: HomeViewModel, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showBorrowDialog by rememberSaveable { mutableStateOf(false) }
    var showGraceDialog by rememberSaveable { mutableStateOf(false) }

    // 설정 화면에서 권한을 바꾸고 돌아온 경우를 반영하려고 화면이 다시 보일 때마다 확인합니다.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val vpnConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshPermissions()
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
                actions = { TextButton(onClick = onOpenSettings) { Text("설정") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        HomeContent(
            state = state,
            onGrantUsageAccess = { context.startActivity(viewModel.usageAccessSettingsIntent()) },
            onGrantVpnConsent = { requestVpnConsent(context, vpnConsentLauncher::launch, viewModel::refreshPermissions) },
            onGrantNotifications = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startActivity(viewModel.notificationSettingsIntent())
                }
            },
            onBorrowClick = { showBorrowDialog = true },
            onGraceClick = { showGraceDialog = true },
            onCancelGrace = viewModel::cancelGrace,
            modifier = Modifier.padding(innerPadding),
        )
    }

    if (showBorrowDialog) {
        BorrowDialog(
            options = state.borrowOptions,
            onSelect = { bytes ->
                showBorrowDialog = false
                viewModel.borrow(bytes)
            },
            onDismiss = { showBorrowDialog = false },
        )
    }
    if (showGraceDialog) {
        GraceDialog(
            onSelect = { minutes ->
                showGraceDialog = false
                viewModel.startGrace(minutes)
            },
            onDismiss = { showGraceDialog = false },
        )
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
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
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
            Text(
                text = "첫 측정을 기다리는 중입니다",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 48.dp),
            )
            return@Column
        }

        AssistChip(onClick = {}, label = { Text(badgeLabel(state.badge)) })
        UsageGauge(
            usedBytes = status.usedBytes,
            allowanceBytes = status.allowanceBytes,
            remainingBytes = status.remainingBytes,
            color = badgeColor(state.badge),
        )

        state.graceUntil?.let { graceUntil ->
            Text(
                text = "임시 해제 중 · ${GraceText.remaining(graceUntil, Instant.now())}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }

        CycleSummary(state, status)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onBorrowClick, modifier = Modifier.weight(1f)) { Text("미리 빌리기") }
            if (state.graceUntil != null) {
                FilledTonalButton(onClick = onCancelGrace, modifier = Modifier.weight(1f)) { Text("임시 해제 취소") }
            } else {
                FilledTonalButton(onClick = onGraceClick, modifier = Modifier.weight(1f)) { Text("임시 해제") }
            }
        }
    }
}

@Composable
private fun CycleSummary(state: HomeUiState, status: TodayStatus) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "이번 주기 ${state.cycleDay} / ${state.cycleTotalDays}일째",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        LinearProgressIndicator(
            progress = { status.cycleProgressPercent },
            modifier = Modifier.fillMaxWidth(),
        )
        val overQuota = state.monthlyQuotaBytes > 0 && status.projectedCycleEndUsageBytes > state.monthlyQuotaBytes
        Text(
            text = "지금 속도로는 주기 말에 약 ${ByteFormatter.format(status.projectedCycleEndUsageBytes)} " +
                "사용합니다 (월 총량 ${ByteFormatter.format(state.monthlyQuotaBytes)})",
            style = MaterialTheme.typography.bodyMedium,
            color = if (overQuota) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun badgeColor(badge: HomeBadge): Color = when (badge) {
    HomeBadge.NORMAL -> MaterialTheme.colorScheme.primary
    HomeBadge.WARNING -> MaterialTheme.colorScheme.tertiary
    HomeBadge.GRACE -> MaterialTheme.colorScheme.secondary
    HomeBadge.OVER_LIMIT, HomeBadge.BLOCKED -> MaterialTheme.colorScheme.error
}

private fun badgeLabel(badge: HomeBadge): String = when (badge) {
    HomeBadge.NORMAL -> "정상"
    HomeBadge.WARNING -> "경고 · 한도에 가까워졌습니다"
    HomeBadge.OVER_LIMIT -> "한도 초과"
    HomeBadge.GRACE -> "임시 해제 중"
    HomeBadge.BLOCKED -> "차단 중"
}

@Composable
private fun BorrowDialog(options: List<BorrowOption>, onSelect: (Long) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("미리 빌리기") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "이후 날짜의 몫을 오늘로 미리 가져옵니다. 그만큼 내일부터의 하루 몫이 줄어듭니다. " +
                        "이후 날짜의 최소 보장량을 지킬 수 없는 금액은 선택할 수 없습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                options.forEach { option ->
                    OutlinedButton(
                        onClick = { onSelect(option.bytes) },
                        enabled = option.allowed,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("+${ByteFormatter.format(option.bytes)}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

@Composable
private fun GraceDialog(onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("임시 해제") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "선택한 시간 동안 한도를 넘어도 차단하지 않습니다. 시간이 지나면 자동으로 다시 차단됩니다.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                GRACE_MINUTE_OPTIONS.forEach { minutes ->
                    OutlinedButton(onClick = { onSelect(minutes) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${minutes}분")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

@Preview(showBackground = true)
@Composable
private fun HomeContentPreview() {
    val status = TodayStatus(
        date = LocalDate.of(2027, 1, 10),
        allowanceBytes = 85_700_000,
        usedBytes = 52_400_000,
        remainingBytes = 33_300_000,
        cycleProgressPercent = 10f / 31f,
        projectedCycleEndUsageBytes = 1_650_000_000,
        isBlocked = false,
    )
    DataQuotaTheme {
        HomeContent(
            state = HomeUiState(
                status = status,
                badge = HomeBadge.NORMAL,
                cycleDay = 10,
                cycleTotalDays = 31,
                monthlyQuotaBytes = 2_400_000_000,
            ),
            onGrantUsageAccess = {},
            onGrantVpnConsent = {},
            onGrantNotifications = {},
            onBorrowClick = {},
            onGraceClick = {},
            onCancelGrace = {},
        )
    }
}
