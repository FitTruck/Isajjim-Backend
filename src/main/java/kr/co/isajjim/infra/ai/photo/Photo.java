package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.IntPointer;
import org.bytedeco.opencv.opencv_core.Mat;

import java.nio.charset.StandardCharsets;
import java.util.function.DoubleUnaryOperator;

import static org.bytedeco.opencv.global.opencv_core.CV_8UC1;
import static org.bytedeco.opencv.global.opencv_imgcodecs.IMREAD_COLOR_RGB;
import static org.bytedeco.opencv.global.opencv_imgcodecs.IMWRITE_JPEG_QUALITY;
import static org.bytedeco.opencv.global.opencv_imgcodecs.imdecode;
import static org.bytedeco.opencv.global.opencv_imgcodecs.imencode;
import static org.bytedeco.opencv.global.opencv_imgproc.COLOR_RGB2BGR;
import static org.bytedeco.opencv.global.opencv_imgproc.cvtColor;

/** 방향을 바로잡은 RGB 사진. 픽셀은 JVM 힙 밖에 있으므로 다 쓰면 닫아야 한다. */
final class Photo implements AutoCloseable {

    record PixelSize(int width, int height) {
        /** 비율을 유지하며 긴 변을 limit 이하로 줄인다. */
        PixelSize fitWithin(int limit) {
            if (width <= limit && height <= limit) {
                return this;
            }
            double aspect = (double) width / height;
            return aspect > 1
                    ? new PixelSize(limit, closest(limit / aspect, side -> side == 0 ? 0 : Math.abs(aspect - limit / side)))
                    : new PixelSize(closest(limit * aspect, side -> Math.abs(aspect - side / limit)), limit);
        }

        private static int closest(double side, DoubleUnaryOperator error) {
            double down = Math.floor(side);
            double up = Math.ceil(side);
            return (int) Math.max(1, error.applyAsDouble(up) < error.applyAsDouble(down) ? up : down);
        }
    }

    static final int MAX_PIXELS = 25_000_000;
    private static final int MODEL_EDGE = 1536;
    private static final int JPEG_QUALITY = 90;

    private final Mat pixels;

    Photo(Mat pixels) {
        this.pixels = pixels;
    }

    /** JPEG, PNG, WebP, GIF만 읽는다. OpenCV는 확장자와 관계없이 다른 형식도 열기 때문에 내용을 먼저 확인한다. */
    static Photo decode(byte[] file) {
        if (!isSupported(file)) {
            throw new PhotoAnalysisException("지원하지 않는 사진 형식");
        }
        Mat decoded;
        try (Mat encoded = new Mat(file)) {
            decoded = imdecode(encoded, IMREAD_COLOR_RGB);
        } catch (RuntimeException e) {
            throw new PhotoAnalysisException("사진을 읽을 수 없음");
        }
        if (decoded.empty() || decoded.total() > MAX_PIXELS) {
            String reason = decoded.empty() ? "손상된 사진" : "사진 해상도 초과";
            decoded.close();
            throw new PhotoAnalysisException(reason);
        }
        return new Photo(decoded);
    }

    private static boolean isSupported(byte[] file) {
        String header = new String(file, 0, Math.min(file.length, 12), StandardCharsets.ISO_8859_1);
        return header.startsWith("\u00FF\u00D8\u00FF") || header.startsWith("\u0089PNG\r\n\u001A\n")
                || header.startsWith("GIF8") || header.startsWith("RIFF") && header.startsWith("WEBP", 8);
    }

    Mat pixels() {
        return pixels;
    }

    PixelSize size() {
        return new PixelSize(pixels.cols(), pixels.rows());
    }

    /** 모델에 보낼 JPEG. 픽셀만 다시 인코딩하므로 위치 정보 같은 EXIF가 남지 않는다. */
    byte[] toModelJpeg() {
        PixelSize target = size().fitWithin(MODEL_EDGE);
        try (Mat resized = PixelResampler.BICUBIC.resize(pixels, target.width(), target.height());
             Mat bgr = new Mat();
             BytePointer encoded = new BytePointer();
             IntPointer options = new IntPointer(IMWRITE_JPEG_QUALITY, JPEG_QUALITY)) {
            cvtColor(resized, bgr, COLOR_RGB2BGR);
            imencode(".jpg", bgr, encoded, options);
            byte[] jpeg = new byte[Math.toIntExact(encoded.limit())];
            encoded.get(jpeg);
            return jpeg;
        }
    }

    Mat toGray() {
        Mat gray = new Mat(pixels.rows(), pixels.cols(), CV_8UC1);
        byte[] rgb = new byte[pixels.cols() * 3];
        byte[] line = new byte[pixels.cols()];
        for (int y = 0; y < pixels.rows(); y++) {
            pixels.ptr(y).get(rgb);
            for (int x = 0; x < line.length; x++) {
                line[x] = (byte) (((rgb[3 * x] & 0xFF) * 19595 + (rgb[3 * x + 1] & 0xFF) * 38470
                        + (rgb[3 * x + 2] & 0xFF) * 7471 + 0x8000) >> 16);
            }
            gray.ptr(y).put(line);
        }
        return gray;
    }

    @Override
    public void close() {
        pixels.close();
    }
}
