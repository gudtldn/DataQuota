package dev.gudtldn.dataquota.service

import dev.gudtldn.dataquota.data.local.prefs.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 감시 주기의 결과를 받아 경고·차단 알림을 띄웁니다.
 *
 * 무엇을 알릴지는 [QuotaAlertPolicy]가 정하고, 이 클래스는 직전 상태를 기억하고 알림을 표시하는 일만 합니다.
 * 감시 루프 하나에서만 차례로 불리므로 별도 동기화는 두지 않습니다.
 */
@Singleton
class QuotaAlertTracker @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val quotaNotifier: QuotaNotifier,
) {
    /** null이면 아직 첫 주기 전입니다. 경고 날짜만 저장소에서 복원하고, 차단 여부는 첫 주기에서 새로 잡습니다. */
    private var memory: AlertMemory? = null

    suspend fun onTick(result: TickResult) {
        val previous = memory ?: AlertMemory(warnedDate = settingsRepository.lastWarnedDate.first())
        val warnThresholdPercent = settingsRepository.warnThresholdPercent.first()

        val evaluation = QuotaAlertPolicy.evaluate(previous, result, warnThresholdPercent)
        val warnedDate = evaluation.memory.warnedDate
        if (warnedDate != null && warnedDate != previous.warnedDate) {
            settingsRepository.setLastWarnedDate(warnedDate)
        }
        memory = evaluation.memory
        evaluation.alerts.forEach(quotaNotifier::showAlert)
    }
}
