package kr.co.isajjim.global.utils;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class PageRequests {

    private static final int MAX_PAGE_SIZE = 100;

    // 크기가 최대치를 넘으면 최대치로 줄인다.
    public static Pageable of(int page, int size) {
        int limitedSize = Math.min(size, MAX_PAGE_SIZE);
        if (page < 0 || size <= 0 || (long) page * limitedSize > Integer.MAX_VALUE) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        return PageRequest.of(page, limitedSize);
    }

    // 정렬 순서가 쿼리에 고정돼 있을 때 요청의 sort 값을 버린다.
    public static Pageable unsorted(Pageable pageable) {
        return pageable.isPaged() ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()) : pageable;
    }
}
