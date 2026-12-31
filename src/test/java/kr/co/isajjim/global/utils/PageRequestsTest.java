package kr.co.isajjim.global.utils;

import kr.co.isajjim.global.exception.BaseException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageRequestsTest {

    @Test
    @DisplayName("한 번에 100개보다 많이 요청하면 100개까지만 조회한다.")
    void limitsPageSize() {
        // when
        Pageable pageable = PageRequests.of(2, 1000);

        // then
        assertThat(pageable).isEqualTo(PageRequest.of(2, 100));
    }

    @ParameterizedTest
    @CsvSource({"-1, 20", "0, 0", "2147483647, 100"})
    @DisplayName("조회할 수 없는 페이지를 요청하면 거절한다.")
    void rejectsInvalidPage(int page, int size) {
        // when & then
        assertThatThrownBy(() -> PageRequests.of(page, size)).isInstanceOf(BaseException.class);
    }

    @Test
    @DisplayName("정렬이 정해진 목록은 요청한 정렬을 무시하고 같은 페이지를 조회한다.")
    void ignoresRequestedSort() {
        // given
        Pageable requested = PageRequest.of(3, 20, Sort.by("price"));

        // when
        Pageable pageable = PageRequests.unsorted(requested);

        // then
        assertThat(pageable).isEqualTo(PageRequest.of(3, 20));
    }
}
