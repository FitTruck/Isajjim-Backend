package kr.co.isajjim.domains.payment.domain.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

// 수수료율을 설정해야 앱 결제가 켜진다. 정하지 않은 수수료율로 정산하는 일을 막는다.
@Component
public class FeePolicy {

    private static final BigDecimal MAX_PERCENT = BigDecimal.valueOf(100);

    private final Integer basisPoints;

    public FeePolicy(@Value("${payment.fee-rate-percent:}") String percent) {
        this.basisPoints = percent.isBlank() ? null : toBasisPoints(new BigDecimal(percent.trim()));
    }

    public boolean isEnabled() {
        return basisPoints != null;
    }

    public int basisPoints() {
        if (basisPoints == null) {
            throw new IllegalStateException("수수료율이 설정되지 않았습니다.");
        }
        return basisPoints;
    }

    private static int toBasisPoints(BigDecimal percent) {
        if (percent.signum() < 0 || percent.compareTo(MAX_PERCENT) > 0) {
            throw new IllegalArgumentException("payment.fee-rate-percent는 0~100이어야 합니다.");
        }
        return percent.movePointRight(2).intValueExact();
    }
}
