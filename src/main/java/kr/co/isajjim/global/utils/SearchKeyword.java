package kr.co.isajjim.global.utils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class SearchKeyword {

    // 빈 검색어는 조건 없이 전체를 찾도록 null로 바꾼다.
    public static String normalize(String keyword) {
        return (keyword == null || keyword.isBlank()) ? null : keyword.trim();
    }
}
