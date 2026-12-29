package kr.co.isajjim.infra.ai.photo;

import jakarta.annotation.PreDestroy;
import kr.co.isajjim.domains.image.application.response.ImageAnalysisDto;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse.FurnitureInfo;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse.ImageResult;
import kr.co.isajjim.infra.ai.photo.ViewLinker.LinkedItem;
import kr.co.isajjim.infra.ai.photo.ViewLinker.View;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

/**
 * 견적 한 건의 사진을 Gemini로 분석한다. 같은 사진은 한 번만 보내고, 여러 사진에 나온 같은 물건은 하나로 묶는다.
 * 한 장이라도 실패하면 짐이 빠진 견적이 되므로 전체를 실패로 끝낸다.
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "infra.ai.mode", havingValue = "gemini")
public class PhotoAnalyzer {

    private static final int MAX_CONCURRENCY = 16;

    private final PhotoDownloader downloader;
    private final GeminiVision vision;
    private final S3Service s3Service;
    private final ExecutorService photos;
    // 펼친 사진은 한 장에 최대 75MB다. 모델 응답을 기다리는 동안에는 갖고 있지 않으므로 한 장씩만 처리한다.
    private final Semaphore pixels = new Semaphore(1, true);

    PhotoAnalyzer(PhotoDownloader downloader, GeminiVision vision, S3Service s3Service,
                  @Value("${infra.ai.gemini.concurrency:4}") int concurrency) {
        if (concurrency < 1 || concurrency > MAX_CONCURRENCY) {
            throw new IllegalArgumentException("사진 동시 분석 수(AI_GEMINI_CONCURRENCY)는 1~" + MAX_CONCURRENCY + "여야 합니다.");
        }
        OpenCv.load();
        this.downloader = downloader;
        this.vision = vision;
        this.s3Service = s3Service;
        this.photos = Executors.newFixedThreadPool(concurrency, task -> new Thread(task, "Photo"));
    }

    /** 사진 한 장의 분석 결과. 같은 사진이 이미 있으면 source가 그 사진의 순번이고 나머지는 비어 있다. */
    private record Shot(int source, Photo.PixelSize size, List<Detection> detections, ViewFeatures features) {}

    /** 모델에 보낼 준비를 마친 사진 */
    private record Prepared(int source, Photo.PixelSize size, byte[] jpeg, ViewFeatures features) {}

    /** 견적 한 건에서 지금까지 나온 서로 다른 장면. 비슷한 사진이 꼬리를 물고 합쳐지지 않도록 원본하고만 비교한다. */
    private static final class Scenes {
        private final Map<Integer, Frame> frames = new TreeMap<>();
        private final List<ViewFeatures> features = new ArrayList<>();
        private volatile boolean failed;

        /** 한 장이 실패하면 견적 전체가 실패하므로 남은 사진은 모델에 보내지 않는다. */
        void requireNoFailure() {
            if (failed) {
                throw new PhotoAnalysisException("다른 사진의 실패로 중단");
            }
        }

        synchronized int register(int index, Frame frame) {
            for (var known : frames.entrySet()) {
                if (known.getValue().isSameAs(frame)) {
                    frame.close();
                    return known.getKey();
                }
            }
            frames.put(index, frame);
            return index;
        }

        synchronized ViewFeatures keep(ViewFeatures view) {
            features.add(view);
            return view;
        }

        synchronized void release() {
            frames.values().forEach(Frame::close);
            features.forEach(ViewFeatures::close);
        }
    }

    /** processing이 false가 되면 견적이 이미 끝난 것이므로 남은 사진을 내려받거나 모델에 보내지 않고 실패한다. */
    public AIAnalysisResponse analyze(List<ImageAnalysisDto> images, BooleanSupplier processing) {
        Scenes scenes = new Scenes();
        List<Future<Shot>> tasks = IntStream.range(0, images.size())
                .mapToObj(i -> photos.submit(() -> analyze(i, images.get(i), images.size() > 1, scenes, processing)))
                .toList();
        try {
            return new AIAnalysisResponse(results(images, collect(tasks)), null);
        } finally {
            scenes.release();
        }
    }

    private Shot analyze(int index, ImageAnalysisDto image, boolean compare, Scenes scenes, BooleanSupplier processing) {
        scenes.requireNoFailure();
        try {
            requireProcessing(processing);
            // 차례를 기다리는 동안 만료되지 않도록 내려받기 직전에 서명한다.
            byte[] file = downloader.download(s3Service.generateRoomPhotoReadUrl(image.url()));
            Prepared prepared = prepare(index, file, compare, scenes);
            scenes.requireNoFailure();
            requireProcessing(processing);
            List<Detection> detections = prepared.source() == index
                    ? vision.detect(prepared.jpeg(), prepared.size(), image.id()) : List.of();
            return new Shot(prepared.source(), prepared.size(), detections, prepared.features());
        } catch (RuntimeException | Error e) {
            // 메모리 부족 같은 오류도 여기서 기록하지 않으면 원인이 남지 않는다.
            scenes.failed = true;
            log.warn("사진 분석 실패. imageId={}, reason={}", image.id(),
                    e instanceof PhotoAnalysisException ? e.getMessage() : e.getClass().getSimpleName());
            throw e;
        }
    }

    private static void requireProcessing(BooleanSupplier processing) {
        if (!processing.getAsBoolean()) {
            throw new PhotoAnalysisException("이미 끝난 견적이라 중단");
        }
    }

    private Prepared prepare(int index, byte[] file, boolean compare, Scenes scenes) {
        pixels.acquireUninterruptibly();
        try (Photo photo = Photo.decode(file)) {
            int source = compare ? scenes.register(index, Frame.of(photo)) : index;
            if (source != index) {
                return new Prepared(source, photo.size(), null, null);
            }
            ViewFeatures features = compare ? scenes.keep(ViewFeatures.of(photo)) : null;
            return new Prepared(index, photo.size(), photo.toModelJpeg(), features);
        } finally {
            pixels.release();
        }
    }

    /** 실패하더라도 시작한 사진이 모두 끝나기를 기다린다. 그 전에는 특징점 메모리를 해제할 수 없다. */
    private static List<Shot> collect(List<Future<Shot>> tasks) {
        List<Shot> shots = new ArrayList<>();
        boolean interrupted = false;
        for (Future<Shot> task : tasks) {
            while (true) {
                try {
                    shots.add(task.get());
                    break;
                } catch (ExecutionException e) {
                    break;
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        if (shots.size() != tasks.size()) {
            throw new PhotoAnalysisException("사진 분석 실패");
        }
        return shots;
    }

    private static List<ImageResult> results(List<ImageAnalysisDto> images, List<Shot> shots) {
        // 먼저 분석이 끝난 사진이 아니라 사용자가 먼저 올린 사진을 기준으로 물건 ID를 정한다.
        Map<Integer, Integer> firstPhotos = new TreeMap<>();
        for (int i = 0; i < shots.size(); i++) {
            firstPhotos.putIfAbsent(shots.get(i).source(), i);
        }
        List<Map.Entry<Integer, Integer>> scenes = firstPhotos.entrySet().stream()
                .sorted(Map.Entry.comparingByValue()).toList();
        List<List<LinkedItem>> linked = ViewLinker.link(scenes.stream()
                .map(scene -> new View(scene.getValue(), shots.get(scene.getKey()).detections(),
                        shots.get(scene.getKey()).features()))
                .toList());
        Map<Integer, List<LinkedItem>> itemsBySource = new TreeMap<>();
        for (int i = 0; i < scenes.size(); i++) {
            itemsBySource.put(scenes.get(i).getKey(), linked.get(i));
        }
        return IntStream.range(0, shots.size()).mapToObj(i -> {
            Shot shot = shots.get(i);
            Photo.PixelSize source = shots.get(shot.source()).size();
            boolean duplicate = firstPhotos.get(shot.source()) != i;
            return new ImageResult(images.get(i).id(), itemsBySource.get(shot.source()).stream()
                    .map(item -> toInfo(item, images, duplicate,
                            (double) shot.size().width() / source.width(),
                            (double) shot.size().height() / source.height()))
                    .toList());
        }).toList();
    }

    private static FurnitureInfo toInfo(LinkedItem item, List<ImageAnalysisDto> images, boolean duplicate,
                                        double scaleX, double scaleY) {
        Detection detection = item.detection();
        Detection.Size size = detection.size();
        BoundingBox box = detection.box().scale(scaleX, scaleY);
        String method = duplicate ? "DUPLICATE" : item.original() ? "ORIGINAL" : "OVERLAP";
        return new FurnitureInfo(detection.label(), null,
                size == null ? null : size.width(), size == null ? null : size.depth(),
                size == null ? null : size.height(),
                RoomAnswer.round((box.left() + box.right()) / 2, 1), RoomAnswer.round((box.top() + box.bottom()) / 2, 1),
                images.get(item.key().photo()).id() + ":" + item.key().index(),
                RoomAnswer.round(detection.confidence(), 6),
                List.of(RoomAnswer.round(box.left(), 2), RoomAnswer.round(box.top(), 2),
                        RoomAnswer.round(box.right(), 2), RoomAnswer.round(box.bottom(), 2)),
                method, size == null ? "UNMEASURED" : "MEASURED", null);
    }

    @PreDestroy
    void shutdown() {
        photos.shutdown();
    }
}
