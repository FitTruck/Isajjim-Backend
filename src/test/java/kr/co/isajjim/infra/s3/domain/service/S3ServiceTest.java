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
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.util.Arrays;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class S3ServiceTest {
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
                "http://localhost:9000/");
        String key = local.createKey("room.jpg", S3Folder.ROOM, 7L);
        String url = local.generateFileUrl(key);
        assertThat(url).isEqualTo("http://localhost:9000/test-bucket/" + key);
        assertThatCode(() -> local.validateFileUrl(url, S3Folder.ROOM, 7L)).doesNotThrowAnyException();
        assertFails(() -> local.validateFileUrl(service.generateFileUrl(key), S3Folder.ROOM, 7L),
                ResponseCode.INVALID_FILE_URL);
        assertThatThrownBy(() -> new S3Service(mock(S3Presigner.class), provider, "b", "r", "http://storage:9000"))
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

    private static void assertFails(ThrowingCallable call, ResponseCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BaseException.class,
                e -> assertThat(e.getResponseCode()).isEqualTo(code));
    }
}
