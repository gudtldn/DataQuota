package dev.gudtldn.dataquota.domain.usecase

import dev.gudtldn.dataquota.domain.model.CarrierBasis
import dev.gudtldn.dataquota.domain.model.CycleState
import dev.gudtldn.dataquota.domain.model.DailyRecord
import dev.gudtldn.dataquota.domain.policy.QuotaPolicy
import dev.gudtldn.dataquota.domain.repository.UsageRepository
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * 주기 시작일부터 어제까지 아직 확정되지 않은 날의 사용량을 확정합니다.
 *
 * 하루의 사용량은 "그날이 끝난 시점의 누적 사용량 − 그 전날까지 확정된 사용량의 합"입니다. 이 확정 기록이 있어야
 * 정책이 "오늘 시작 시점의 남은 총량"을 알 수 있어서, 확정이 빠지면 오늘 몫이 항상 `월 총량 / 남은 일수`로만 계산됩니다.
 *
 * 감시 서비스가 꺼져 있던 날은 스냅샷이 없어서 사용량 0으로 확정되고, 그 사이에 쓴 양은 다음 측정에서
 * 오늘 사용량으로 한꺼번에 잡힙니다. 계산 자체는 [computeRecordsToConfirm]에 두어 저장소 없이 테스트합니다.
 */
class ConfirmPastDaysUseCase @Inject constructor(
    private val usageRepository: UsageRepository,
    private val policy: QuotaPolicy,
) {
    /** 새로 확정한 기록을 저장하고 그 목록을 돌려줍니다. */
    suspend operator fun invoke(
        cycle: CycleState,
        today: LocalDate,
        zone: ZoneId,
        carrierPermille: Int = CarrierBasis.DEFAULT_PERMILLE,
    ): List<DailyRecord> {
        val confirmedDates = cycle.dailyRecords.map { it.date }.toSet()
        val cycleStartMs = cycle.cycleStart.atStartOfDay(zone).toInstant().toEpochMilli()

        val cumulativeAtEndOfDay = mutableMapOf<LocalDate, Long?>()
        var date = cycle.cycleStart
        while (date < today) {
            if (date !in confirmedDates) {
                val endOfDayMs = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                cumulativeAtEndOfDay[date] = usageRepository.latestCumulativeBefore(cycleStartMs, endOfDayMs)
            }
            date = date.plusDays(1)
        }

        val records = computeRecordsToConfirm(cycle, today, cumulativeAtEndOfDay, policy, carrierPermille)
        records.forEach { usageRepository.confirmDailyRecord(it) }
        return records
    }

    companion object {
        /**
         * 확정이 필요한 날짜별 기록을 계산하는 순수 함수입니다.
         *
         * [cumulativeAtEndOfDay]는 날짜별로 "그날이 끝나기 전에 기록된 마지막 누적량"이며, 스냅샷이 없으면 null입니다.
         * null이면 그날은 사용하지 않은 것으로 봅니다. 누적량이 이전 확정분보다 작아 보이면(카운터 초기화 등) 0으로 맞춥니다.
         *
         * [cycle]과 누적량은 폰 기준 원래 값이고 사용량도 그대로 기록합니다. 한도만은 사용자가 그날 본 값과 같도록
         * [carrierPermille]로 바꾼 통신사 기준 사용량으로 계산합니다.
         */
        fun computeRecordsToConfirm(
            cycle: CycleState,
            today: LocalDate,
            cumulativeAtEndOfDay: Map<LocalDate, Long?>,
            policy: QuotaPolicy,
            carrierPermille: Int = CarrierBasis.DEFAULT_PERMILLE,
        ): List<DailyRecord> {
            val confirmedDates = cycle.dailyRecords.map { it.date }.toSet()
            val knownRecords = cycle.dailyRecords.toMutableList()
            val created = mutableListOf<DailyRecord>()

            var date = cycle.cycleStart
            while (date < today) {
                if (date !in confirmedDates) {
                    val usedBefore = knownRecords.filter { it.date < date }.sumOf { it.usedBytes }
                    val cumulative = cumulativeAtEndOfDay[date] ?: usedBefore
                    val used = (cumulative - usedBefore).coerceAtLeast(0)
                    val carrierCycle = CarrierBasis.scale(cycle.copy(dailyRecords = knownRecords.toList()), carrierPermille)
                    val allowance = policy.computeDailyAllowance(carrierCycle, date)

                    val record = DailyRecord(date = date, usedBytes = used, allowanceBytes = allowance)
                    knownRecords.add(record)
                    created.add(record)
                }
                date = date.plusDays(1)
            }
            return created
        }
    }
}
