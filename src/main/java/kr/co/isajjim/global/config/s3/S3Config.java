package kr.co.isajjim.global.config.s3;

import kr.co.isajjim.global.utils.SecureEndpoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;

@Configuration
public class S3Config {

    @Value("${infra.aws.credentials.access-key}")
    private String accessKey;

    @Value("${infra.aws.credentials.secret-key}")
    private String secretKey;

    @Value("${infra.aws.region.static}")
    private String region;

    // 비어 있으면 AWS를 쓴다. S3 호환 저장소(E2E의 MinIO 등)는 경로 방식 주소로 접근한다.
    @Value("${infra.aws.s3.endpoint:}")
    private String endpoint;

    /** HTTPS 또는 로컬 주소만 허용하고 끝의 '/'를 뗀다. */
    public static String endpoint(String value) {
        String checked = SecureEndpoint.requireHttps(value.strip());
        return checked.endsWith("/") ? checked.substring(0, checked.length() - 1) : checked;
    }

    @Bean
    public AwsCredentials awsCredentials() {
        return AwsBasicCredentials.create(accessKey, secretKey);
    }

    @Bean
    public S3Presigner s3Presigner(AwsCredentials awsCredentials) {
        var builder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(awsCredentials));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint(endpoint)))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        }
        return builder.build();
    }

    @Bean
    @Lazy
    public S3Client s3Client(AwsCredentials awsCredentials, @Value("${rest-client.read-timeout}") int seconds) {
        var builder = S3Client.builder()
                .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(seconds)))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(awsCredentials));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint(endpoint))).forcePathStyle(true);
        }
        return builder.build();
    }
}
