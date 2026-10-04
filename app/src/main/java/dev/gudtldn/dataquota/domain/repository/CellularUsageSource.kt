package dev.gudtldn.dataquota.domain.repository

/** 셀룰러 누적 사용량을 시스템에서 읽어 오는 출입구입니다. 감시 루프를 가짜 구현으로 테스트할 수 있게 분리했습니다. */
interface CellularUsageSource {
    /**
     * [cycleStartMs]부터 [nowMs]까지의 셀룰러 누적 송수신 바이트 합을 구합니다.
     * 사용정보 접근 권한이 없는 등 조회할 수 없으면 null을 돌려줍니다.
     */
    fun queryCumulativeCellularBytes(cycleStartMs: Long, nowMs: Long): Long?
}
