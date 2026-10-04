package dev.gudtldn.dataquota.data.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** 차단 제외 앱을 고를 때 보여 줄 앱 한 개의 정보입니다. */
data class AppInfo(val packageName: String, val label: String)

/**
 * 기기에 설치된 앱 중 홈 화면에서 실행할 수 있는 앱의 목록을 읽습니다.
 * Android 11부터는 패키지 가시성 제한이 있어서 매니페스트의 `<queries>`에 같은 조건(MAIN/LAUNCHER)을 선언해 두어야 합니다.
 */
@Singleton
class InstalledAppsSource @Inject constructor(@ApplicationContext private val context: Context) {

    /** 이름순으로 정렬한 목록을 돌려줍니다. 이 앱 자신은 제외합니다. */
    suspend fun loadLaunchableApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }

        resolved
            .map { AppInfo(packageName = it.activityInfo.packageName, label = it.loadLabel(packageManager).toString()) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
}
