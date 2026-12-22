package kr.co.isajjim.global.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    @DisplayName("처리하지 못한 예외는 메시지 없이 원인 예외 타입과 애플리케이션 코드 위치를 기록한다.")
    @Test
    void describesCauseChainAndApplicationFramesWithoutMessages() {
        var root = new IllegalStateException("secret-root");
        var wrapped = new RuntimeException("secret-wrapper", new IllegalArgumentException("secret-cause", root));

        String description = GlobalExceptionHandler.describe(wrapped);

        assertThat(description)
                .contains("java.lang.RuntimeException", "java.lang.IllegalArgumentException",
                        "java.lang.IllegalStateException",
                        "GlobalExceptionHandlerTest.describesCauseChainAndApplicationFramesWithoutMessages")
                .doesNotContain("secret", "org.junit");
    }

    @DisplayName("원인 예외가 자기 자신을 순환 참조해도 기록 길이가 제한된다.")
    @Test
    void cyclicCausesAreBounded() {
        var first = new RuntimeException();
        var second = new IllegalStateException(first);
        first.initCause(second);

        String description = GlobalExceptionHandler.describe(first);

        assertThat(description.split("java.lang.").length - 1).isLessThanOrEqualTo(10);
    }
}
