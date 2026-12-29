package kr.co.isajjim.infra.s3.domain.service;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.s3.domain.constant.S3Folder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.beans.factory.ObjectProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class S3ServiceTest {
    private static final Duration TTL = Duration.ofMinutes(10);
    private final S3Client client = mock(S3Client.class);
    private final ObjectProvider<S3Client> provider = new ObjectProvider<>() {
        @Override public S3Client getObject() { return client; }
    };
    private final S3Service service = new S3Service(mock(S3Presigner.class), provider, "test-bucket", "ap-northeast-2");

    @DisplayName("업로드 파일 이름은 추측할 수 없고, 소유자와 폴더가 다르면 사용할 수 없다.")
    @Test
    void objectNameIsOpaqueAndBoundToOwnerAndPurpose() {
        String key = service.createKey("내 방 사진.JPG", S3Folder.ROOM, 7L);
        assertThat(key).matches("room/7/[a-f0-9-]{36}\\.jpg");
        String url = service.generateFileUrl(key);
        assertThatCode(() -> service.validateFileUrl(url, S3Folder.ROOM, 7L)).doesNotThrowAnyException();
        assertFails(() -> service.validateFileUrl(url, S3Folder.ROOM, 70L), ResponseCode.INVALID_FILE_URL);
        assertFails(() -> service.validateFileUrl(url, S3Folder.PROFILE, 7L), ResponseCode.INVALID_FILE_URL);
        for (String invalid : new String[]{url + "?q=1", url + "#a", url.replace("/7/", "/7/../7/"),
                url.replace(".com/", ".com.evil.invalid/"), url.replace("https:", "http:"),
                url.replace("/7/", "/%37/"), url.replace(".jpg", ".svg")}) {
            assertFails(() -> service.validateFileUrl(invalid, S3Folder.ROOM, 7L), ResponseCode.INVALID_FILE_URL);
        }
    }

    @DisplayName("S3 호환 저장소 주소를 쓰면 경로 방식 URL을 만들고, 소유자 검사는 그대로 적용한다.")
    @Test
    void compatibleStorageEndpointUsesPathStyleUrlsAndKeepsOwnershipChecks() {
        var local = new S3Service(mock(S3Presigner.class), provider, "test-bucket", "ap-northeast-2",
                "http://localhost:9000/", TTL);
        String key = local.createKey("room.jpg", S3Folder.ROOM, 7L);
        String url = local.generateFileUrl(key);
        assertThat(url).isEqualTo("http://localhost:9000/test-bucket/" + key);
        assertThatCode(() -> local.validateFileUrl(url, S3Folder.ROOM, 7L)).doesNotThrowAnyException();
        assertFails(() -> local.validateFileUrl(service.generateFileUrl(key), S3Folder.ROOM, 7L),
                ResponseCode.INVALID_FILE_URL);
        assertThatThrownBy(() -> new S3Service(mock(S3Presigner.class), provider, "b", "r", "http://storage:9000", TTL))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("경로 문자가 섞였거나 확장자가 없는 파일 이름은 이름 오류로 거부한다.")
    @ParameterizedTest
    @ValueSource(strings = {"../a.jpg", "a\\b.jpg", "noExtension", "a.jpg?b.jpg", "a\n.jpg"})
    void rejectsMalformedFileNames(String name) {
        assertFails(() -> service.createKey(name, S3Folder.ROOM, 7L), ResponseCode.INVALID_FILE_NAME);
    }

    @DisplayName("이미지가 아닌 확장자는 형식 오류로 거부한다.")
    @ParameterizedTest
    @ValueSource(strings = {"a.svg", "a.html", "a.PDF"})
    void rejectsUnsupportedFileTypes(String name) {
        assertFails(() -> service.createKey(name, S3Folder.ROOM, 7L), ResponseCode.UNSUPPORTED_FILE_TYPE);
    }

    @DisplayName("형식 오류 메시지는 실제로 허용하는 확장자를 빠짐없이 안내한다.")
    @Test
    void unsupportedTypeMessageListsExactlyTheAllowedExtensions() {
        var listed = Pattern.compile("\\(([^)]*)\\)").matcher(ResponseCode.UNSUPPORTED_FILE_TYPE.getMessage());
        assertThat(listed.find()).isTrue();
        assertThat(Arrays.stream(listed.group(1).split(",")).map(String::trim))
                .containsExactlyInAnyOrderElementsOf(S3Service.supportedExtensions());
    }

    @DisplayName("프로필 이미지를 정리할 때 기존 형식이나 다른 사용자의 파일은 삭제하지 않는다.")
    @Test
    void profileCleanupNeverDeletesLegacyOrForeignObjects() {
        String key = service.createKey("photo.png", S3Folder.PROFILE, 8L);
        String url = service.generateFileUrl(key);
        service.deleteProfileImage(7L, url);
        service.deleteProfileImage(8L, service.generateFileUrl("profile/old_photo.png"));
        service.deleteProfileImage(8L, service.generateFileUrl(service.createKey("photo.png", S3Folder.ROOM, 8L)));
        service.deleteProfileImage(8L, "https://other.invalid/" + key);
        verifyNoInteractions(client);
        service.deleteProfileImage(8L, url);
        verify(client).deleteObject(DeleteObjectRequest.builder().bucket("test-bucket").key(key).build());
    }

    @DisplayName("집 사진 주소는 정해진 시간만 열리는 조회 전용 서명 주소로 바뀌고, 헤더 없이 열 수 있다.")
    @Test
    void roomPhotosAreSignedForAShortTime() {
        String url = service.generateFileUrl(service.createKey("room.jpg", S3Folder.ROOM, 7L));
        URI signed = URI.create(signing(TTL).generateRoomPhotoReadUrl(url));
        assertThat(signed.toString()).startsWith(url + "?");
        assertThat(signed.getQuery().split("&"))
                .contains("X-Amz-Expires=600", "X-Amz-SignedHeaders=host")
                .anyMatch(value -> value.matches("X-Amz-Signature=[0-9a-f]{64}"))
                .noneMatch(value -> value.contains("test-secret"));
        assertThat(signing(Duration.ofSeconds(90)).generateRoomPhotoReadUrl(url)).contains("X-Amz-Expires=90&");
        // 서명 주소를 새 견적에 다시 넣어 저장할 수는 없다.
        assertFails(() -> service.validateFileUrl(signed.toString(), S3Folder.ROOM, 7L), ResponseCode.INVALID_FILE_URL);
    }

    @DisplayName("사용자별 폴더를 쓰기 전에 저장한 한글·공백 파일 이름도 원래 키 그대로 서명한다.")
    @Test
    void legacyRoomKeysAreSignedWithTheirOriginalName() {
        String key = "room/7b1c_내 방 100%+1.jpg";
        URI signed = URI.create(signing(TTL).generateRoomPhotoReadUrl(service.generateFileUrl(key)));
        assertThat(signed.getPath()).isEqualTo("/" + key);
        assertThat(signed.getRawPath()).doesNotContain(" ", "방");
        assertThat(signed.getRawQuery()).contains("X-Amz-Signature=");
    }

    @DisplayName("이 버킷의 집 사진이 아닌 주소는 서명하지 않고 그대로 돌려준다.")
    @Test
    void onlyRoomPhotosInThisBucketAreSigned() {
        var signing = signing(TTL);
        for (S3Folder folder : S3Folder.values()) {
            if (folder != S3Folder.ROOM) {
                String url = service.generateFileUrl(service.createKey("a.jpg", folder, 7L));
                assertThat(signing.generateRoomPhotoReadUrl(url)).isEqualTo(url);
            }
        }
        for (String url : new String[]{"https://storage.googleapis.com/old-bucket/a.jpg",
                "https://test-bucket.s3.ap-northeast-2.amazonaws.com.evil.invalid/room/7/a.jpg",
                "https://other.s3.ap-northeast-2.amazonaws.com/room/7/a.jpg",
                service.generateFileUrl("room-other/a.jpg")}) {
            assertThat(signing.generateRoomPhotoReadUrl(url)).isEqualTo(url);
        }
        assertThat(signing.generateRoomPhotoReadUrl(null)).isNull();
    }

    @DisplayName("유효 시간이 0 이하이면 서버를 시작할 수 없다.")
    @Test
    void rejectsNonPositiveReadUrlTtl() {
        assertThatIllegalArgumentException().isThrownBy(() -> signing(Duration.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> signing(Duration.ofSeconds(-1)));
    }

    private S3Service signing(Duration ttl) {
        var presigner = S3Presigner.builder().region(Region.AP_NORTHEAST_2)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test-access", "test-secret"))).build();
        return new S3Service(presigner, provider, "test-bucket", "ap-northeast-2", "", ttl);
    }

    private static void assertFails(ThrowingCallable call, ResponseCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BaseException.class,
                e -> assertThat(e.getResponseCode()).isEqualTo(code));
    }
}
