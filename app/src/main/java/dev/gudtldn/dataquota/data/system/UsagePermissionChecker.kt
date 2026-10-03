package dev.gudtldn.dataquota.data.system

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * `PACKAGE_USAGE_STATS`(사용정보 접근)는 매니페스트 선언만으로는 부여되지 않는 특별 권한이라
 * AppOpsManager로 실제 상태를 확인하고, 없으면 시스템 설정 화면으로 유도해야 합니다.
 */
@Singleton
class UsagePermissionChecker @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** 사용자를 "사용정보 접근" 설정 화면으로 보냅니다. 이 앱 페이지를 바로 열도록 패키지를 지정합니다. */
    fun buildUsageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
}
