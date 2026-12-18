package kr.co.isajjim.infra.s3.domain.service;

import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.s3.domain.constant.S3Folder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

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
        assertThatThrownBy(() -> service.validateFileUrl(url, S3Folder.ROOM, 70L)).isInstanceOf(BaseException.class);
        assertThatThrownBy(() -> service.validateFileUrl(url, S3Folder.PROFILE, 7L)).isInstanceOf(BaseException.class);
        for (String invalid : new String[]{url + "?q=1", url + "#a", url.replace("/7/", "/7/../7/"),
                url.replace(".com/", ".com.evil.invalid/"), url.replace("https:", "http:"),
                url.replace("/7/", "/%37/"), url.replace(".jpg", ".svg")}) {
            assertThatThrownBy(() -> service.validateFileUrl(invalid, S3Folder.ROOM, 7L)).isInstanceOf(BaseException.class);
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
        assertThatThrownBy(() -> local.validateFileUrl(service.generateFileUrl(key), S3Folder.ROOM, 7L))
                .isInstanceOf(BaseException.class);
        assertThatThrownBy(() -> new S3Service(mock(S3Presigner.class), provider, "b", "r", "http://storage:9000"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("확장자가 허용되지 않거나 경로 문자가 섞인 파일 이름으로는 업로드 키를 만들 수 없다.")
    @ParameterizedTest
    @ValueSource(strings = {"a.svg", "a.html", "../a.jpg", "a\\b.jpg", "noExtension", "a.jpg?b.jpg", "a\n.jpg"})
    void rejectsUnsupportedKeys(String name) {
        assertThatThrownBy(() -> service.createKey(name, S3Folder.ROOM, 7L)).isInstanceOf(BaseException.class);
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
}
