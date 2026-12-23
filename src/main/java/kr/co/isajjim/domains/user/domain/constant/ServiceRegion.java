package kr.co.isajjim.domains.user.domain.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Optional;

@Getter
@RequiredArgsConstructor
public enum ServiceRegion {
    SEOUL("서울"),
    BUSAN("부산"),
    DAEGU("대구"),
    INCHEON("인천"),
    GWANGJU("광주"),
    DAEJEON("대전"),
    ULSAN("울산"),
    SEJONG("세종"),
    GYEONGGI("경기"),
    GANGWON("강원"),
    CHUNGBUK("충북", "충청북도"),
    CHUNGNAM("충남", "충청남도"),
    JEONBUK("전북", "전라북도"),
    JEONNAM("전남", "전라남도"),
    GYEONGBUK("경북", "경상북도"),
    GYEONGNAM("경남", "경상남도"),
    JEJU("제주");

    private final String description;
    private final String formerName;

    ServiceRegion(String description) {
        this(description, description);
    }

    // "서울"과 "서울특별시"처럼 줄인 이름과 전체 이름을 모두 받는다.
    public static Optional<ServiceRegion> fromAddress(String address) {
        if (address == null) {
            return Optional.empty();
        }
        String trimmed = address.strip();
        return Arrays.stream(values())
                .filter(region -> trimmed.startsWith(region.description) || trimmed.startsWith(region.formerName))
                .findFirst();
    }
}
