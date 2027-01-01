package kr.co.isajjim.domains.estimate.domain.constant;

// 견적에 필요한 트럭이나 업체가 보유한 트럭의 크기별 대수
public record TruckFleet(long oneTon, long twoPointFiveTon, long fiveTon) {

    // 짐을 나눠 실을 수 없는 경우가 있어 적재량 합이 아니라 크기별로 비교한다. 작은 트럭 자리는 큰 트럭이 대신할 수 있다.
    public boolean covers(TruckFleet required) {
        return fiveTon >= required.fiveTon
                && fiveTon + twoPointFiveTon >= required.fiveTon + required.twoPointFiveTon
                && fiveTon + twoPointFiveTon + oneTon >= required.fiveTon + required.twoPointFiveTon + required.oneTon;
    }

    public long capacityKg() {
        return oneTon * 1_000 + twoPointFiveTon * 2_500 + fiveTon * 5_000;
    }
}
