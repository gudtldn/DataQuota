package dev.gudtldn.dataquota.ui.settings

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gudtldn.dataquota.ui.theme.DataQuotaTheme
import dev.gudtldn.dataquota.ui.theme.NumericTitle
import kotlin.math.roundToInt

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
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") }
                },
            )
        },
        // 저장은 입력 칸에만 해당하지만, 긴 화면 어디에서든 바로 누를 수 있게 아래에 고정합니다.
        bottomBar = { SaveBar(enabled = state.loaded, onSave = viewModel::save) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        SettingsContent(
            state = state,
            onQuotaChange = viewModel::onQuotaChange,
            onCycleStartDayChange = viewModel::onCycleStartDayChange,
            onCarrierRatioChange = viewModel::onCarrierRatioChange,
            onLastDayReserveChange = viewModel::onLastDayReserveChange,
            onWarnThresholdChange = viewModel::onWarnThresholdChange,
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
private fun SaveBar(enabled: Boolean, onSave: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Button(
            onClick = onSave,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .height(52.dp),
        ) {
            Text("저장", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun SettingsContent(
    state: SettingsUiState,
    onQuotaChange: (String) -> Unit,
    onCycleStartDayChange: (String) -> Unit,
    onCarrierRatioChange: (String) -> Unit,
    onLastDayReserveChange: (String) -> Unit,
    onWarnThresholdChange: (Int) -> Unit,
    onBlockingEnabledChange: (Boolean) -> Unit,
    onOpenAppPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        SettingsSection(title = "요금제", hint = "아래 저장 버튼을 눌러야 적용돼요") {
            OutlinedTextField(
                value = state.form.quotaGb,
                onValueChange = onQuotaChange,
                label = { Text("월 데이터 총량") },
                suffix = { Text("GB") },
                isError = state.errors.quotaGb != null,
                supportingText = { Text(state.errors.quotaGb ?: "요금제의 월 데이터 총량을 통신사 기준 그대로 넣습니다. 예: 2.4") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.form.cycleStartDay,
                onValueChange = onCycleStartDayChange,
                label = { Text("주기 시작일") },
                suffix = { Text("일") },
                isError = state.errors.cycleStartDay != null,
                supportingText = {
                    Text(state.errors.cycleStartDay ?: "요금제가 갱신되는 날짜입니다(1~28). 29일 이후는 달마다 달라서 지원하지 않습니다.")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            CarrierRatioField(
                value = state.form.carrierRatioPercent,
                error = state.errors.carrierRatioPercent,
                onValueChange = onCarrierRatioChange,
            )
            OutlinedTextField(
                value = state.form.lastDayReserveMb,
                onValueChange = onLastDayReserveChange,
                label = { Text("마지막 날 예비분") },
                suffix = { Text("MB") },
                isError = state.errors.lastDayReserveMb != null,
                supportingText = {
                    Text(state.errors.lastDayReserveMb ?: "주기 마지막 날에는 이만큼을 남기고 차단해서 월 총량을 넘지 않게 합니다. 비워 두면 0입니다.")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SettingsSection(title = "경고") {
            // 값은 제목과 같은 줄 끝에 두고, 설명은 그 아래 전체 폭으로 펼칩니다.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("경고 기준", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    text = "${state.form.warnThresholdPercent}%",
                    style = NumericTitle,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = "오늘 한도의 이만큼을 쓰면 경고 알림을 보내고 배지를 바꿉니다",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = state.form.warnThresholdPercent.toFloat(),
                // 눈금 점 대신 매끄럽게 움직이되 값은 5% 단위로 맞춥니다.
                onValueChange = { onWarnThresholdChange((it / 5f).roundToInt() * 5) },
                valueRange = SettingsFormParser.MIN_WARN_PERCENT.toFloat()..SettingsFormParser.MAX_WARN_PERCENT.toFloat(),
            )
        }

        SettingsSection(title = "차단", hint = "바로 적용돼요", contentPadding = 0.dp) {
            val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ListItem(
                headlineContent = { Text("한도를 넘으면 데이터 차단") },
                supportingContent = { Text("끄면 한도를 넘어도 차단하지 않고 알림만 보냅니다") },
                trailingContent = { Switch(checked = state.blockingEnabled, onCheckedChange = onBlockingEnabledChange) },
                colors = itemColors,
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            ListItem(
                headlineContent = { Text("차단 제외 앱") },
                supportingContent = { Text("차단 중에도 통신할 앱입니다. 차단 중에 바꾸면 다음 차단부터 적용돼요") },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${state.whitelistedPackages.size}개", style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                },
                colors = itemColors,
                modifier = Modifier.clickable(onClick = onOpenAppPicker),
            )
        }
    }
}

/** 제목(과 짧은 안내)을 위에 두고 내용을 둥근 카드에 담는 설정 묶음입니다. */
@Composable
private fun SettingsSection(
    title: String,
    hint: String? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(contentPadding), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
        }
    }
}

/**
 * 통신사 집계 비율 칸입니다. 폰과 통신사의 같은 달 사용량을 넣으면 비율을 대신 계산해 주는 대화상자를 엽니다.
 * 대화상자에 넣은 두 숫자는 비율을 구하는 데만 쓰고 저장하지 않습니다.
 */
@Composable
private fun CarrierRatioField(value: String, error: String?, onValueChange: (String) -> Unit) {
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("통신사 집계 비율") },
        suffix = { Text("%") },
        isError = error != null,
        supportingText = {
            Text(error ?: "통신사가 폰보다 7% 적게 세면 93을 넣습니다. 앱의 모든 사용량이 통신사 기준으로 바뀝니다. 비워 두면 100입니다.")
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
    TextButton(onClick = { showCalculator = true }) { Text("지난달 사용량으로 계산하기") }
    if (showCalculator) {
        CarrierRatioCalculatorDialog(
            onApply = { percent ->
                onValueChange(percent)
                showCalculator = false
            },
            onDismiss = { showCalculator = false },
        )
    }
}

@Composable
private fun CarrierRatioCalculatorDialog(onApply: (String) -> Unit, onDismiss: () -> Unit) {
    var phoneGb by rememberSaveable { mutableStateOf("") }
    var carrierGb by rememberSaveable { mutableStateOf("") }
    val percent = SettingsFormParser.ratioPercentFrom(phoneGb, carrierGb)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("비율 계산") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "같은 달(청구 주기)의 사용량을 넣어 주세요. 폰 사용량은 휴대전화 설정의 데이터 사용량에서 볼 수 있습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = phoneGb,
                    onValueChange = { phoneGb = it },
                    label = { Text("폰 사용량") },
                    suffix = { Text("GB") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = carrierGb,
                    onValueChange = { carrierGb = it },
                    label = { Text("통신사 사용량") },
                    suffix = { Text("GB") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                Text(
                    text = if (percent != null) "비율: $percent%" else "두 숫자를 넣으면 비율을 계산합니다.",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { percent?.let(onApply) }, enabled = percent != null) { Text("적용") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
private fun SettingsPreviewFrame(state: SettingsUiState) {
    DataQuotaTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            SettingsContent(
                state = state,
                onQuotaChange = {},
                onCycleStartDayChange = {},
                onCarrierRatioChange = {},
                onLastDayReserveChange = {},
                onWarnThresholdChange = {},
                onBlockingEnabledChange = {},
                onOpenAppPicker = {},
            )
        }
    }
}

private val PreviewSettingsState = SettingsUiState(
    loaded = true,
    form = SettingsForm(quotaGb = "2.4", cycleStartDay = "1", carrierRatioPercent = "93", warnThresholdPercent = 80, lastDayReserveMb = "100"),
    blockingEnabled = true,
    whitelistedPackages = setOf("com.kakao.talk", "com.android.mms"),
)

@Preview(name = "설정", showBackground = true, heightDp = 1100)
@Composable
private fun SettingsContentPreview() = SettingsPreviewFrame(PreviewSettingsState)

@Preview(name = "설정 · 입력 오류 (어두운 테마)", showBackground = true, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsErrorDarkPreview() = SettingsPreviewFrame(
    PreviewSettingsState.copy(errors = SettingsErrors(cycleStartDay = "1부터 28 사이의 정수를 입력해 주세요")),
)
