package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.opencv.opencv_core.Mat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static kr.co.isajjim.infra.ai.photo.TestPhotos.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.bytedeco.opencv.global.opencv_core.CV_8UC3;

class PhotoTest {

    // 시계 방향으로 90도 돌려 보여야 한다는 EXIF(Orientation=6)
    private static final byte[] ROTATED_EXIF = {
            (byte) 0xFF, (byte) 0xE1, 0, 34, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8,
            0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0};

    @DisplayName("휴대폰을 세워 찍은 사진은 바로 세워 분석하고, 모델에 보낼 때 EXIF를 지운다.")
    @Test
    void appliesOrientationAndDropsExif() {
        byte[] jpeg = file(room(1), ".jpg");
        var rotated = new ByteArrayOutputStream();
        rotated.write(jpeg, 0, 2);
        rotated.writeBytes(ROTATED_EXIF);
        rotated.write(jpeg, 2, jpeg.length - 2);

        try (Photo photo = Photo.decode(rotated.toByteArray())) {
            assertThat(photo.size()).isEqualTo(new Photo.PixelSize(HEIGHT, WIDTH));
            assertThat(new String(photo.toModelJpeg(), StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
        }
    }

    @DisplayName("앱이 올릴 수 있는 사진 형식을 읽는다.")
    @ParameterizedTest
    @ValueSource(strings = {".jpg", ".png", ".webp", ".gif"})
    void readsSupportedFormats(String extension) {
        try (Photo photo = Photo.decode(file(room(1), extension))) {
            assertThat(photo.size()).isEqualTo(new Photo.PixelSize(WIDTH, HEIGHT));
        }
    }

    @DisplayName("이름만 사진으로 바꾼 다른 형식은 열지 않는다.")
    @ParameterizedTest
    @ValueSource(strings = {".tiff", ".bmp", ".ppm"})
    void rejectsOtherImageFormats(String extension) {
        byte[] file = file(room(1), extension);
        assertThatThrownBy(() -> Photo.decode(file)).isInstanceOf(PhotoAnalysisException.class);
    }

    @DisplayName("사진이 아니거나 손상된 파일은 분석하지 않는다.")
    @Test
    void rejectsUnreadableFiles() {
        OpenCv.load();
        for (byte[] file : new byte[][]{new byte[0], "<html></html>".getBytes(StandardCharsets.UTF_8),
                Arrays.copyOf(file(room(1), ".jpg"), 20)}) {
            assertThatThrownBy(() -> Photo.decode(file)).isInstanceOf(PhotoAnalysisException.class);
        }
    }

    @DisplayName("2,500만 화소가 넘는 사진은 분석하지 않는다.")
    @Test
    void rejectsOversizedPhotos() {
        OpenCv.load();
        byte[] file = png(new Mat(5001, 5000, CV_8UC3));
        assertThatThrownBy(() -> Photo.decode(file)).isInstanceOf(PhotoAnalysisException.class);
    }

    @DisplayName("큰 사진은 비율을 유지하며 긴 변을 1,536픽셀로 줄이고, 작은 사진은 그대로 둔다.")
    @ParameterizedTest
    @CsvSource({"2048,1536,1536,1152", "1536,2048,1152,1536", "4032,3024,1536,1152", "800,600,800,600", "5000,1,1536,1"})
    void fitsWithinModelEdge(int width, int height, int expectedWidth, int expectedHeight) {
        assertThat(new Photo.PixelSize(width, height).fitWithin(1536))
                .isEqualTo(new Photo.PixelSize(expectedWidth, expectedHeight));
    }
}
