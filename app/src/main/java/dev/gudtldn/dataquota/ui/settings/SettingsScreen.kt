package dev.gudtldn.dataquota.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gudtldn.dataquota.ui.theme.DataQuotaTheme

/** 설정 화면입니다. 상태를 모으고 대화상자 표시만 다루며, 그리는 일은 [SettingsContent]에 맡깁니다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAppPicker by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("설정") },
                navigationIcon = { TextButton(onClick = onBack) { Text("뒤로") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        SettingsContent(
            state = state,
            onQuotaChange = viewModel::onQuotaChange,
            onCycleStartDayChange = viewModel::onCycleStartDayChange,
            onManualOffsetChange = viewModel::onManualOffsetChange,
            onWarnThresholdChange = viewModel::onWarnThresholdChange,
            onSave = viewModel::save,
            onBlockingEnabledChange = viewModel::setBlockingEnabled,
            onOpenAppPicker = { showAppPicker = true },
            modifier = Modifier.padding(innerPadding),
        )
    }

    if (showAppPicker) {
        AppPickerDialog(
            apps = state.apps,
            selected = state.whitelistedPackages,
            onToggle = viewModel::toggleWhitelisted,
            onDismiss = { showAppPicker = false },
        )
    }
}

@Composable
fun SettingsContent(
    state: SettingsUiState,
    onQuotaChange: (String) -> Unit,
    onCycleStartDayChange: (String) -> Unit,
    onManualOffsetChange: (String) -> Unit,
    onWarnThresholdChange: (Int) -> Unit,
    onSave: () -> Unit,
    onBlockingEnabledChange: (Boolean) -> Unit,
    onOpenAppPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionTitle("요금제")
        OutlinedTextField(
            value = state.form.quotaGb,
            onValueChange = onQuotaChange,
            label = { Text("월 데이터 총량") },
            suffix = { Text("GB") },
            isError = state.errors.quotaGb != null,
            supportingText = { Text(state.errors.quotaGb ?: "요금제의 월 데이터 총량입니다. 예: 2.4") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.form.cycleStartDay,
            onValueChange = onCycleStartDayChange,
            label = { Text("주기 시작일") },
            suffix = { Text("일") },
            isError = state.errors.cycleStartDay != null,
            supportingText = { Text(state.errors.cycleStartDay ?: "요금제가 갱신되는 날짜입니다(1~28). 29일 이후는 달마다 달라서 지원하지 않습니다.") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle("사용량 보정")
        OutlinedTextField(
            value = state.form.manualOffsetMb,
            onValueChange = onManualOffsetChange,
            label = { Text("수동 보정") },
            suffix = { Text("MB") },
            isError = state.errors.manualOffsetMb != null,
            supportingText = {
                Text(state.errors.manualOffsetMb ?: "통신사 앱의 사용량이 이 앱보다 30MB 많으면 30, 적으면 -30을 입력합니다. 비워 두면 0입니다.")
            },
            // 숫자 키패드에는 '-'가 없는 기기가 있어서 일반 문자 키패드를 씁니다.
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle("경고")
        Text(
            text = "오늘 한도의 ${state.form.warnThresholdPercent}%를 쓰면 경고로 표시합니다",
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            value = state.form.warnThresholdPercent.toFloat(),
            onValueChange = { onWarnThresholdChange(it.toInt()) },
            valueRange = SettingsFormParser.MIN_WARN_PERCENT.toFloat()..SettingsFormParser.MAX_WARN_PERCENT.toFloat(),
            steps = (SettingsFormParser.MAX_WARN_PERCENT - SettingsFormParser.MIN_WARN_PERCENT) / 5 - 1,
        )

        Button(onClick = onSave, enabled = state.loaded, modifier = Modifier.fillMaxWidth()) {
            Text("저장")
        }

        HorizontalDivider()

        SectionTitle("차단")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("한도를 넘으면 데이터 차단", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "끄면 한도를 넘어도 차단하지 않고 알림만 표시합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = state.blockingEnabled, onCheckedChange = onBlockingEnabledChange)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("차단 제외 앱", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "여기에 넣은 앱은 차단 중에도 통신할 수 있습니다. 차단 중에 바꾸면 다음 차단부터 적용됩니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onOpenAppPicker, modifier = Modifier.fillMaxWidth()) {
                Text("앱 선택 (${state.whitelistedPackages.size}개 선택됨)")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Preview(showBackground = true)
@Composable
private fun SettingsContentPreview() {
    DataQuotaTheme {
        SettingsContent(
            state = SettingsUiState(
                loaded = true,
                form = SettingsForm(quotaGb = "2.4", cycleStartDay = "1", manualOffsetMb = "0", warnThresholdPercent = 80),
                errors = SettingsErrors(cycleStartDay = "1부터 28 사이의 정수를 입력해 주세요"),
            ),
            onQuotaChange = {},
            onCycleStartDayChange = {},
            onManualOffsetChange = {},
            onWarnThresholdChange = {},
            onSave = {},
            onBlockingEnabledChange = {},
            onOpenAppPicker = {},
        )
    }
}
