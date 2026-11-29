package dev.gudtldn.dataquota.ui.settings

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.gudtldn.dataquota.data.system.AppInfo
import dev.gudtldn.dataquota.ui.theme.DataQuotaTheme
import kotlin.math.abs

/**
 * 차단 제외 앱을 고르는 전체 화면 대화상자입니다. 이름이나 패키지 이름으로 검색할 수 있습니다.
 * 이미 선택된 앱을 위쪽에 모아 보여 주되, 대화상자를 연 시점의 선택으로만 정렬해서 체크할 때 항목이 움직이지 않게 합니다.
 */
@Composable
fun AppPickerDialog(
    apps: List<AppInfo>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        AppPickerContent(apps, selected, onToggle, onDismiss)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerContent(
    apps: List<AppInfo>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val initiallySelected = remember { selected }
    val visibleApps = remember(apps, query) {
        apps
            .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true) }
            .sortedByDescending { it.packageName in initiallySelected }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("차단 제외 앱")
                        Text(
                            "${selected.size}개 선택됨",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "닫기") } },
                actions = { TextButton(onClick = onDismiss) { Text("완료") } },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("앱 이름 또는 패키지 검색") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "검색어 지우기") }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (apps.isEmpty()) {
                Text(
                    "앱 목록을 불러오는 중입니다",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(visibleApps, key = { it.packageName }) { app ->
                    ListItem(
                        headlineContent = { Text(app.label) },
                        supportingContent = { Text(app.packageName) },
                        leadingContent = { AppInitial(app.label) },
                        trailingContent = { Checkbox(checked = app.packageName in selected, onCheckedChange = null) },
                        modifier = Modifier.clickable { onToggle(app.packageName) },
                    )
                }
            }
        }
    }
}

/** 앱 아이콘 대신 쓰는, 이름 첫 글자를 담은 원입니다. 이름마다 같은 색이 나오도록 이름으로 색을 고릅니다. */
@Composable
private fun AppInitial(label: String) {
    val palette = listOf(
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
    )
    val (container, content) = palette[abs(label.hashCode()) % palette.size]
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Text(label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = content)
    }
}

@Preview(name = "차단 제외 앱", showBackground = true, heightDp = 700)
@Composable
private fun AppPickerPreview() {
    DataQuotaTheme {
        Surface {
            AppPickerContent(
                apps = listOf(
                    AppInfo("com.kakao.talk", "카카오톡"),
                    AppInfo("com.android.mms", "메시지"),
                    AppInfo("com.google.android.youtube", "YouTube"),
                    AppInfo("com.nhn.android.search", "네이버"),
                    AppInfo("com.kbankwith.smartbank", "케이뱅크"),
                ),
                selected = setOf("com.kakao.talk", "com.android.mms"),
                onToggle = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "차단 제외 앱 (어두운 테마)", showBackground = true, heightDp = 700, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppPickerDarkPreview() = AppPickerPreview()
