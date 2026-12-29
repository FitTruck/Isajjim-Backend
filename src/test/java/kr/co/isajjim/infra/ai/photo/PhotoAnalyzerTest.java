package kr.co.isajjim.infra.ai.photo;

import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.domains.image.application.response.ImageAnalysisDto;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse.FurnitureInfo;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse.ImageResult;
import kr.co.isajjim.infra.ai.photo.Detection.Size;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import org.bytedeco.opencv.opencv_core.Mat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static kr.co.isajjim.infra.ai.photo.TestPhotos.*;
import static org.assertj.core.api.Assertions.*;
import static org.bytedeco.opencv.global.opencv_imgproc.INTER_AREA;
import static org.bytedeco.opencv.global.opencv_imgproc.resize;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PhotoAnalyzerTest {

    private final PhotoDownloader downloader = mock(PhotoDownloader.class);
    private final GeminiVision vision = mock(GeminiVision.class);
    private final S3Service s3 = mock(S3Service.class);
    private final PhotoAnalyzer analyzer = new PhotoAnalyzer(downloader, vision, s3, 1);
    private final List<ImageAnalysisDto> images = new ArrayList<>();
    private final AtomicBoolean processing = new AtomicBoolean(true);

    @AfterEach
    void shutdown() {
        analyzer.shutdown();
    }

    @DisplayName("한 물건이 겹치는 두 사진에 나오면 같은 물건으로 묶고, 옆에 있는 같은 종류의 물건은 따로 센다.")
    @Test
    void sameItemInOverlappingPhotosIsCountedOnce() {
        Mat room = room(100);
        photo(png(room), sofa(1800, 100, 120, 330, 440), sofa(2200, 420, 120, 720, 440));
        photo(png(crop(room, 40, 30, 410, 530)), sofa(1770, 60, 90, 290, 410));

        List<ImageResult> results = analyze();

        assertThat(items(results, 0)).extracting(FurnitureInfo::objectId).containsExactly("1:0", "1:1");
        assertThat(items(results, 0)).extracting(FurnitureInfo::matchMethod).containsOnly("ORIGINAL");
        assertThat(items(results, 1)).singleElement().satisfies(item -> {
            assertThat(item.objectId()).isEqualTo("1:0");
            assertThat(item.matchMethod()).isEqualTo("OVERLAP");
            assertThat(item.width()).isEqualTo(1770);
            assertThat(item.bboxXyxy()).containsExactly(60d, 90d, 290d, 410d);
        });
    }

    @DisplayName("종류와 크기, 위치가 같아도 다른 방에서 찍은 물건은 합치지 않는다.")
    @Test
    void itemsInDifferentRoomsStaySeparate() {
        photo(png(room(100)), sofa(1800, 100, 120, 330, 440));
        photo(png(room(59)), sofa(1800, 100, 120, 330, 440));

        List<ImageResult> results = analyze();

        assertThat(items(results, 0).get(0).objectId()).isEqualTo("1:0");
        assertThat(items(results, 1).get(0).objectId()).isEqualTo("2:0");
    }

    @DisplayName("같은 사진을 다시 저장하거나 줄여서 올리면 한 번만 분석하고, 좌표는 각 사진의 크기에 맞춘다.")
    @Test
    void copiesOfOnePhotoAreAnalyzedOnce() {
        Mat room = smoothRoom(100, 4);
        Mat half = new Mat();
        resize(room, half, new org.bytedeco.opencv.opencv_core.Size(WIDTH / 2, HEIGHT / 2), 0, 0, INTER_AREA);
        photo(png(room), sofa(1800, 100, 120, 330, 440));
        photo(file(room, ".jpg"));
        photo(png(half));

        List<ImageResult> results = analyze();

        verify(vision, times(1)).detect(any(), any(), any());
        assertThat(results).allSatisfy(result -> assertThat(result.objects()).singleElement()
                .extracting(FurnitureInfo::objectId).isEqualTo("1:0"));
        assertThat(items(results, 1).get(0).matchMethod()).isEqualTo("DUPLICATE");
        assertThat(items(results, 1).get(0).bboxXyxy()).containsExactly(100d, 120d, 330d, 440d);
        assertThat(items(results, 2).get(0).bboxXyxy()).containsExactly(50d, 60d, 165d, 220d);
        assertThat(items(results, 2).get(0).centerX()).isEqualTo(107.5);
        assertThat(items(results, 2).get(0).width()).isEqualTo(1800);
    }

    @DisplayName("잘린 사진에서 둘로 나뉘어 잡힌 식탁은 넓은 사진에서 하나로 확인되면 한 개로 센다.")
    @Test
    void tableSplitByCropIsJoinedWhenWiderPhotoShowsOneTable() {
        Mat room = smoothRoom(100, 3);
        photo(png(crop(room, 20, 20, 760, 560)), table(80, 90, 355, 268), table(230, 93, 469, 278));
        photo(png(room), table(100, 110, 500, 310));

        List<ImageResult> results = analyze();

        assertThat(items(results, 0)).singleElement().satisfies(item -> {
            assertThat(item.bboxXyxy()).containsExactly(80d, 90d, 469d, 278d);
            // 조각의 치수를 더하지 않는다. 크기는 전체가 보이는 사진에서 가져온다.
            assertThat(item.measurementStatus()).isEqualTo("UNMEASURED");
        });
        assertThat(items(results, 1)).singleElement().satisfies(item -> {
            assertThat(item.objectId()).isEqualTo("1:0");
            assertThat(item.width()).isEqualTo(1100);
        });
    }

    @DisplayName("사진 한 장이라도 분석하지 못하면 전체가 실패하고, 남은 사진은 모델에 보내지 않는다.")
    @Test
    void oneFailedPhotoFailsTheEstimateAndStopsFurtherRequests() {
        photo(png(room(1)), sofa(1800, 100, 120, 330, 440));
        photo("not a photo".getBytes());
        photo(png(room(3)), sofa(1800, 100, 120, 330, 440));

        assertThatThrownBy(this::analyze).isInstanceOf(PhotoAnalysisException.class);

        verify(vision, times(1)).detect(any(), any(), eq(1L));
        verifyNoMoreInteractions(vision);
    }

    @DisplayName("메모리 부족 같은 오류가 나도 분석이 실패로 끝나고 남은 사진은 보내지 않는다.")
    @Test
    void errorsFailTheEstimate() {
        photo(png(room(1)));
        photo(png(room(2)));
        when(vision.detect(any(), any(), eq(1L))).thenThrow(new OutOfMemoryError("test"));

        assertThatThrownBy(this::analyze).isInstanceOf(PhotoAnalysisException.class);

        verify(vision, never()).detect(any(), any(), eq(2L));
    }

    @DisplayName("분석 중에 견적이 시간 초과로 끝나면 남은 사진은 내려받지도 모델에 보내지도 않는다.")
    @Test
    void stopsStartingPhotosWhenTheEstimateHasEnded() {
        photo(png(room(1)));
        photo(png(room(2)));
        photo(png(room(3)));
        when(vision.detect(any(), any(), eq(1L))).thenAnswer(call -> {
            processing.set(false);
            return List.of();
        });

        assertThatThrownBy(this::analyze).isInstanceOf(PhotoAnalysisException.class);

        verify(downloader, times(1)).download(any());
        verify(vision, times(1)).detect(any(), any(), any());
    }

    @DisplayName("사진을 내려받는 동안 견적이 끝나면 그 사진을 모델에 보내지 않는다.")
    @Test
    void doesNotSendPhotoWhenTheEstimateEndsDuringDownload() {
        byte[] file = png(room(1));
        photo(file);
        when(downloader.download(any())).thenAnswer(call -> {
            processing.set(false);
            return file;
        });

        assertThatThrownBy(this::analyze).isInstanceOf(PhotoAnalysisException.class);

        verify(vision, never()).detect(any(), any(), any());
    }

    @DisplayName("폭이 1픽셀인 사진이 섞여 있어도 나머지 사진을 분석한다.")
    @Test
    void degeneratePhotoDoesNotFailTheEstimate() {
        photo(png(room(1)), sofa(1800, 100, 120, 330, 440));
        photo(png(crop(room(2), 0, 0, 1, HEIGHT)));

        assertThat(items(analyze(), 0)).hasSize(1);
    }

    @DisplayName("기다리는 동안 만료되지 않도록 사진마다 내려받기 직전에 서명한다.")
    @Test
    void signsEachPhotoRightBeforeDownloadingIt() {
        photo(png(room(1)), sofa(1800, 100, 120, 330, 440));
        photo(png(room(2)), sofa(1800, 100, 120, 330, 440));

        analyze();

        var order = inOrder(s3, downloader);
        for (int id = 1; id <= 2; id++) {
            order.verify(s3).generateRoomPhotoReadUrl("https://photos.example/" + id);
            order.verify(downloader).download("https://signed.example/" + id);
        }
    }

    @DisplayName("동시 분석 수가 범위를 벗어나면 서버를 시작할 수 없다.")
    @Test
    void rejectsInvalidConcurrency() {
        for (int concurrency : new int[]{0, 17}) {
            assertThatIllegalArgumentException().isThrownBy(() -> new PhotoAnalyzer(downloader, vision, s3, concurrency));
        }
    }

    private void photo(byte[] file, Detection... detections) {
        long id = images.size() + 1;
        images.add(new ImageAnalysisDto(id, "https://photos.example/" + id));
        // 저장된 주소로는 내려받을 수 없고, 서명한 주소로만 받을 수 있다.
        when(s3.generateRoomPhotoReadUrl("https://photos.example/" + id)).thenReturn("https://signed.example/" + id);
        when(downloader.download("https://signed.example/" + id)).thenReturn(file);
        when(vision.detect(any(), any(), eq(id))).thenReturn(List.of(detections));
    }

    private List<ImageResult> analyze() {
        return analyzer.analyze(images, processing::get).results();
    }

    private static List<FurnitureInfo> items(List<ImageResult> results, int index) {
        return results.get(index).objects();
    }

    private static Detection sofa(double width, double left, double top, double right, double bottom) {
        return new Detection(FurnitureLabel.SOFA, 0.88, new BoundingBox(left, top, right, bottom),
                new Size(width, 860, 840));
    }

    private static Detection table(double left, double top, double right, double bottom) {
        return new Detection(FurnitureLabel.COFFEE_TABLE, 0.7, new BoundingBox(left, top, right, bottom),
                new Size(1100, 620, 500));
    }
}
