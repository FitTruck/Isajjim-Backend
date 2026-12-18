package kr.co.isajjim.global.config.llm;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LlmConfig {

    @Bean(destroyMethod = "close")
    public Client geminiClient(@Value("${rest-client.read-timeout}") int readSeconds) {
        HttpOptions options = HttpOptions.builder().timeout(Math.multiplyExact(readSeconds, 1_000)).build();
        return Client.builder().httpOptions(options).build();
    }
}
