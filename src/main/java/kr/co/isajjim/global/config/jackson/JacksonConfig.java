package kr.co.isajjim.global.config.jackson;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class JacksonConfig {

    // Jackson 3는 날짜를 ISO-8601 문자열로 쓰고 java.time을 기본 지원한다.
    @Bean
    public JsonMapper objectMapper() {
        return JsonMapper.builder()
                .changeDefaultPropertyInclusion(value -> value.withValueInclusion(JsonInclude.Include.NON_NULL))
                .build();
    }
}
