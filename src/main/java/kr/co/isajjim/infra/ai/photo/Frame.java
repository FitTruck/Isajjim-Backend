package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.DoublePointer;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Size;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import static org.bytedeco.opencv.global.opencv_core.CV_8UC1;
import static org.bytedeco.opencv.global.opencv_core.meanStdDev;
import static org.bytedeco.opencv.global.opencv_imgproc.blur;

/** 같은 견적에 두 번 올린 사진을 모델 호출 전에 찾기 위한 축소본과 해시. */
final class Frame implements AutoCloseable {

    private static final int PREVIEW_EDGE = 512;
    private static final int MIN_EDGE = 256;
    private static final double MIN_DEVIATION = 12;

    private final Photo.PixelSize size;
    private final byte[] digest;
    /** 너무 작거나 무늬가 없어 비교할 수 없으면 null */
    private final Mat preview;

    private Frame(Photo.PixelSize size, byte[] digest, Mat preview) {
        this.size = size;
        this.digest = digest;
        this.preview = preview;
    }

    static Frame of(Photo photo) {
        return new Frame(photo.size(), digest(photo.pixels()), preview(photo));
    }

    boolean isSameAs(Frame other) {
        if (size.equals(other.size) && Arrays.equals(digest, other.digest)) {
            return true;
        }
        if (preview == null || other.preview == null || preview.rows() != other.preview.rows()
                || preview.cols() != other.preview.cols()
                || (long) size.width() * other.size.height() != (long) size.height() * other.size.width()) {
            return false;
        }
        // 압축과 크기 조절에서 생기는 차이만 허용한다. 작은 물건 하나가 전체 평균에 묻히지 않도록 국소 차이도 본다.
        byte[] one = bytes(preview);
        byte[] two = bytes(other.preview);
        byte[] peaks = new byte[one.length / 3];
        long total = 0;
        for (int i = 0; i < one.length; i++) {
            int difference = Math.abs((one[i] & 0xFF) - (two[i] & 0xFF));
            total += difference;
            if (difference > (peaks[i / 3] & 0xFF)) {
                peaks[i / 3] = (byte) difference;
            }
        }
        return total <= 1.35 * one.length && max(peaks) <= 18 && max(blurred(peaks)) <= 6;
    }

    private byte[] blurred(byte[] values) {
        try (BytePointer pointer = new BytePointer(values);
             Mat source = new Mat(preview.rows(), preview.cols(), CV_8UC1, pointer);
             Mat target = new Mat();
             Size window = new Size(8, 8)) {
            blur(source, target, window);
            return bytes(target);
        }
    }

    private static byte[] bytes(Mat mat) {
        byte[] values = new byte[Math.toIntExact(mat.total() * mat.channels())];
        mat.data().get(values);
        return values;
    }

    private static int max(byte[] values) {
        int max = 0;
        for (byte value : values) {
            max = Math.max(max, value & 0xFF);
        }
        return max;
    }

    private static Mat preview(Photo photo) {
        Photo.PixelSize size = photo.size();
        if (Math.min(size.width(), size.height()) < MIN_EDGE) {
            return null;
        }
        double longSide = Math.max(size.width(), size.height());
        Mat preview = PixelResampler.BILINEAR.resize(photo.pixels(),
                (int) Math.max(1, Math.rint(size.width() * (double) PREVIEW_EDGE / longSide)),
                (int) Math.max(1, Math.rint(size.height() * (double) PREVIEW_EDGE / longSide)));
        if (!isTextured(preview)) {
            preview.close();
            return null;
        }
        return preview;
    }

    private static boolean isTextured(Mat preview) {
        try (Mat mean = new Mat(); Mat deviation = new Mat()) {
            meanStdDev(preview, mean, deviation);
            double[] values = new double[3];
            new DoublePointer(deviation.data()).get(values);
            return Arrays.stream(values).max().orElse(0) >= MIN_DEVIATION;
        }
    }

    private static byte[] digest(Mat pixels) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] line = new byte[pixels.cols() * pixels.channels()];
            for (int y = 0; y < pixels.rows(); y++) {
                pixels.ptr(y).get(line);
                digest.update(line);
            }
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        if (preview != null) {
            preview.close();
        }
    }
}
