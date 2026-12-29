package kr.co.isajjim.infra.s3.domain.service;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.s3.domain.constant.S3Folder;
import kr.co.isajjim.global.config.s3.S3Config;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URL;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class S3Service {

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png", "webp", "image/webp",
            "heic", "image/heic", "heif", "image/heif", "gif", "image/gif", "avif", "image/avif"
    );
    private static final Pattern FILE_NAME = Pattern.compile("[^/\\\\?#\\p{Cntrl}]+\\.([a-zA-Z0-9]+)");
    private static final Pattern OBJECT_NAME = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.([a-z0-9]+)");

    private final S3Presigner s3Presigner;
    private final ObjectProvider<S3Client> s3Client;
    private final String bucketName;
    private final String baseUrl;
    private final Duration readUrlTtl;

    public S3Service(S3Presigner s3Presigner, ObjectProvider<S3Client> s3Client, String bucketName, String region) {
        this(s3Presigner, s3Client, bucketName, region, "", Duration.ofMinutes(10));
    }

    // endpoint가 비어 있으면 AWS 주소를 쓴다. 값은 S3 호환 저장소(E2E의 MinIO 등)에서만 설정한다.
    @Autowired
    public S3Service(S3Presigner s3Presigner, ObjectProvider<S3Client> s3Client,
                     @Value("${infra.aws.s3.bucket}") String bucketName,
                     @Value("${infra.aws.region.static}") String region,
                     @Value("${infra.aws.s3.endpoint:}") String endpoint,
                     @Value("${infra.aws.s3.read-url-ttl:10m}") Duration readUrlTtl) {
        if (readUrlTtl.isZero() || readUrlTtl.isNegative()) {
            throw new IllegalArgumentException("infra.aws.s3.read-url-ttl must be positive");
        }
        this.s3Presigner = s3Presigner;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
        this.baseUrl = endpoint.isBlank()
                ? "https://" + bucketName + ".s3." + region + ".amazonaws.com/"
                : S3Config.endpoint(endpoint) + "/" + bucketName + "/";
        this.readUrlTtl = readUrlTtl;
    }

    public String createKey(String fileName, S3Folder folder, Long userId) {
        var match = FILE_NAME.matcher(fileName);
        if (!match.matches()) {
            throw new BaseException(ResponseCode.INVALID_FILE_NAME);
        }
        String extension = match.group(1).toLowerCase(Locale.ROOT);
        if (!CONTENT_TYPES.containsKey(extension)) {
            throw new BaseException(ResponseCode.UNSUPPORTED_FILE_TYPE);
        }
        return prefix(folder, userId) + UUID.randomUUID() + "." + extension;
    }

    public URL generatePresignedUrl(String key) {
        String extension = key.substring(key.lastIndexOf('.') + 1);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(CONTENT_TYPES.get(extension))
                .build();
        return s3Presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(2))
                .putObjectRequest(request)
                .build()).url();
    }

    public String generateFileUrl(String key) {
        return baseUrl + key;
    }

    /**
     * 저장된 집 사진 주소를 잠시만 열리는 서명 주소로 바꾼다. 볼 권한을 확인한 뒤에만 호출하고, 결과는 저장하거나 로그에 남기지 않는다.
     * 저장소를 옮기기 전의 주소처럼 이 버킷의 집 사진이 아니면 서명할 수 없으므로 그대로 돌려준다.
     */
    public String generateRoomPhotoReadUrl(String fileUrl) {
        if (fileUrl == null || !fileUrl.startsWith(baseUrl + S3Folder.ROOM.getPath() + "/")) {
            return fileUrl;
        }
        // 예전 파일 이름에는 한글이나 공백이 있을 수 있다. 저장된 값은 인코딩하지 않은 키이며 SDK가 인코딩한다.
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(fileUrl.substring(baseUrl.length()))
                .build();
        return s3Presigner.presignGetObject(GetObjectPresignRequest.builder()
                .signatureDuration(readUrlTtl)
                .getObjectRequest(request)
                .build()).url().toString();
    }

    // 다른 사용자의 파일인지, 다른 용도의 파일인지, 형식이 잘못됐는지는 구분하지 않는다.
    // 구분하면 응답만으로 다른 사용자의 파일이 있는지 알아낼 수 있다.
    public void validateFileUrl(String fileUrl, S3Folder folder, Long userId) {
        if (!isOwnedFile(fileUrl, folder, userId)) {
            throw new BaseException(ResponseCode.INVALID_FILE_URL);
        }
    }

    public void deleteProfileImage(Long userId, String fileUrl) {
        // 소유자를 증명할 수 없는 기존 URL은 프로필 연결만 해제한다.
        if (!isOwnedFile(fileUrl, S3Folder.PROFILE, userId)) {
            return;
        }
        s3Client.getObject().deleteObject(DeleteObjectRequest.builder()
                .bucket(bucketName)
                .key(fileUrl.substring(baseUrl.length()))
                .build());
    }

    private boolean isOwnedFile(String url, S3Folder folder, Long userId) {
        String expected = baseUrl + prefix(folder, userId);
        if (url == null || !url.startsWith(expected)) {
            return false;
        }
        var match = OBJECT_NAME.matcher(url).region(expected.length(), url.length());
        return match.matches() && CONTENT_TYPES.containsKey(match.group(1));
    }

    static Set<String> supportedExtensions() {
        return CONTENT_TYPES.keySet();
    }

    private String prefix(S3Folder folder, Long userId) {
        return folder.getPath() + "/" + userId + "/";
    }
}
