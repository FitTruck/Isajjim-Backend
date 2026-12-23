package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.opencv.opencv_core.KeyPointVector;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_features2d.SIFT;

/**
 * 다른 사진과 겹치는 곳을 찾기 위한 특징점과 작은 색상 참고본. 모든 좌표는 색상 참고본 기준이다.
 * 원본 사진은 만든 뒤 바로 버릴 수 있다.
 */
final class ViewFeatures implements AutoCloseable {

    private static final int GRAY_EDGE = 1024;
    private static final double COLOR_EDGE = 320;
    private static final int MAX_POINTS = 650;

    private final float[][] points;
    private final Mat descriptors;
    private final Mat color;
    private final double scaleX;
    private final double scaleY;
    private final long pixelCount;

    private ViewFeatures(float[][] points, Mat descriptors, Mat color, Photo.PixelSize original) {
        this.points = points;
        this.descriptors = descriptors;
        this.color = color;
        this.scaleX = (double) color.cols() / original.width();
        this.scaleY = (double) color.rows() / original.height();
        this.pixelCount = (long) original.width() * original.height();
    }

    static ViewFeatures of(Photo photo) {
        Photo.PixelSize original = photo.size();
        Photo.PixelSize gray = original.fitWithin(GRAY_EDGE);
        double ratio = Math.min(1, COLOR_EDGE / Math.max(gray.width(), gray.height()));
        int width = (int) Math.max(1, Math.rint(gray.width() * ratio));
        int height = (int) Math.max(1, Math.rint(gray.height() * ratio));

        Mat descriptors = new Mat();
        float[][] points = detect(photo, gray, descriptors);
        for (float[] point : points) {
            point[0] = (float) ((point[0] + 0.5f) * ((double) width / gray.width()) - 0.5);
            point[1] = (float) ((point[1] + 0.5f) * ((double) height / gray.height()) - 0.5);
        }
        return new ViewFeatures(points, descriptors,
                PixelResampler.BILINEAR.resize(photo.pixels(), width, height), original);
    }

    private static float[][] detect(Photo photo, Photo.PixelSize size, Mat descriptors) {
        try (Mat full = photo.toGray();
             Mat gray = PixelResampler.BICUBIC.resize(full, size.width(), size.height());
             Mat mask = new Mat();
             SIFT sift = SIFT.create(MAX_POINTS, 3, 0.04, 10, 1.6, false);
             KeyPointVector found = new KeyPointVector()) {
            try {
                sift.detectAndCompute(gray, mask, found, descriptors);
            } catch (RuntimeException e) {
                // 폭이 1픽셀인 사진처럼 특징점을 찾을 수 없으면 다른 사진과 연결하지 않을 뿐 분석은 계속한다.
                return new float[0][];
            }
            float[][] points = new float[Math.toIntExact(found.size())][];
            for (int i = 0; i < points.length; i++) {
                points[i] = new float[]{found.get(i).pt().x(), found.get(i).pt().y()};
            }
            return points;
        }
    }

    float[][] points() {
        return points;
    }

    Mat descriptors() {
        return descriptors;
    }

    Mat color() {
        return color;
    }

    long pixelCount() {
        return pixelCount;
    }

    BoundingBox project(BoundingBox box) {
        return box.scale(scaleX, scaleY);
    }

    @Override
    public void close() {
        descriptors.close();
        color.close();
    }
}
