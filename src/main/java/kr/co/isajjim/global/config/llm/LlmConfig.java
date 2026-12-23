package kr.co.isajjim.global.config.llm;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/** Gemini 키마다 클라이언트를 하나씩 만든다. @Order가 키를 쓰는 순서다. */
@Configuration
public class LlmConfig {

    private static final String FALLBACK_KEY = "infra.google.gemini.fallback-api-key";

    /** 키는 SDK가 환경 변수 GEMINI_API_KEY에서 읽는다. */
    @Bean(destroyMethod = "close")
    @Order(1)
    public Client geminiClient(@Value("${rest-client.read-timeout}") int readSeconds) {
        return Client.builder().httpOptions(options(readSeconds)).build();
    }

    @Bean(destroyMethod = "close")
    @Order(2)
    @Conditional(HasFallbackKey.class)
    public Client geminiFallbackClient(@Value("${" + FALLBACK_KEY + "}") String key,
                                       @Value("${rest-client.read-timeout}") int readSeconds) {
        return Client.builder().apiKey(key).httpOptions(options(readSeconds)).build();
    }

    private static HttpOptions options(int readSeconds) {
        return HttpOptions.builder().timeout(Math.multiplyExact(readSeconds, 1_000)).build();
    }

    /** 배포 환경에서는 변수가 빈 값으로 들어오므로 @ConditionalOnProperty로는 가려낼 수 없다. */
    static class HasFallbackKey implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty(FALLBACK_KEY));
        }
    }
}
