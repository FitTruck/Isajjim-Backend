package kr.co.isajjim.global.config.firebase;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

@Configuration
public class FirebaseConfig {

    @Value("${infra.firebase.key-path}")
    private Resource keyResource;

    @Value("${infra.firebase.use-adc:false}")
    private boolean useApplicationCredentials;

    @Bean(destroyMethod = "delete")
    public FirebaseApp firebaseApp(@Value("${rest-client.connect-timeout}") int connectSeconds,
                                   @Value("${rest-client.read-timeout}") int readSeconds) throws IOException {
        if (!FirebaseApp.getApps().isEmpty()) {
            return FirebaseApp.getInstance();
        }
        FirebaseOptions options = FirebaseOptions.builder()
                .setCredentials(credentials())
                .setConnectTimeout(Math.multiplyExact(connectSeconds, 1_000))
                .setReadTimeout(Math.multiplyExact(readSeconds, 1_000))
                .setWriteTimeout(Math.multiplyExact(readSeconds, 1_000))
                .build();
        return FirebaseApp.initializeApp(options);
    }

    private GoogleCredentials credentials() throws IOException {
        if (useApplicationCredentials) {
            return GoogleCredentials.getApplicationDefault();
        }
        try (InputStream serviceAccount = keyResource.getInputStream()) {
            return ServiceAccountCredentials.fromStream(serviceAccount);
        }
    }
}
