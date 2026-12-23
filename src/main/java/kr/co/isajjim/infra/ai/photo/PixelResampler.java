package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.opencv.opencv_core.Mat;

import java.util.function.DoubleUnaryOperator;

/**
 * 축소할 때 원본 픽셀을 빠짐없이 반영하는 크기 조절. OpenCV의 선형 보간은 픽셀을 건너뛰어 무늬가 깨진다.
 * 사진 비교 기준값을 Pillow로 정했으므로 Pillow의 8비트 고정소수점 계산을 그대로 따른다.
 */
enum PixelResampler {

    BILINEAR(1, x -> Math.max(0, 1 - Math.abs(x))),
    BICUBIC(2, PixelResampler::cubic);

    private static final int PRECISION_BITS = 22;

    private final double support;
    private final DoubleUnaryOperator filter;

    PixelResampler(double support, DoubleUnaryOperator filter) {
        this.support = support;
        this.filter = filter;
    }

    /** 한 출력 픽셀에 쓰는 입력 구간의 시작 위치와 가중치 */
    private record Window(int start, int[] weights) {}

    Mat resize(Mat source, int width, int height) {
        int channels = source.channels();
        int stride = width * channels;
        Window[] columns = windows(source.cols(), width);
        byte[] input = new byte[source.cols() * channels];
        byte[] narrowed = new byte[stride * source.rows()];
        for (int y = 0; y < source.rows(); y++) {
            source.ptr(y).get(input);
            for (int x = 0; x < width; x++) {
                for (int c = 0; c < channels; c++) {
                    narrowed[y * stride + x * channels + c] =
                            weigh(input, columns[x].start() * channels + c, channels, columns[x].weights());
                }
            }
        }
        Window[] rows = windows(source.rows(), height);
        byte[] output = new byte[stride];
        Mat result = new Mat(height, width, source.type());
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < stride; x++) {
                output[x] = weigh(narrowed, rows[y].start() * stride + x, stride, rows[y].weights());
            }
            result.ptr(y).put(output);
        }
        return result;
    }

    private static byte weigh(byte[] pixels, int offset, int step, int[] weights) {
        int sum = 1 << (PRECISION_BITS - 1);
        for (int i = 0; i < weights.length; i++) {
            sum += (pixels[offset + i * step] & 0xFF) * weights[i];
        }
        return (byte) Math.max(0, Math.min(255, sum >> PRECISION_BITS));
    }

    private Window[] windows(int inputSize, int outputSize) {
        Window[] windows = new Window[outputSize];
        if (inputSize == outputSize) {
            for (int i = 0; i < outputSize; i++) {
                windows[i] = new Window(i, new int[]{1 << PRECISION_BITS});
            }
            return windows;
        }
        double scale = (double) inputSize / outputSize;
        double filterScale = Math.max(1, scale);
        double reach = support * filterScale;
        for (int i = 0; i < outputSize; i++) {
            double center = (i + 0.5) * scale;
            int start = Math.max(0, (int) (center - reach + 0.5));
            int end = Math.min(inputSize, (int) (center + reach + 0.5));
            double[] weights = new double[end - start];
            double total = 0;
            for (int j = 0; j < weights.length; j++) {
                weights[j] = filter.applyAsDouble((j + start - center + 0.5) / filterScale);
                total += weights[j];
            }
            int[] fixed = new int[weights.length];
            for (int j = 0; j < weights.length; j++) {
                double value = weights[j] / total * (1 << PRECISION_BITS);
                fixed[j] = (int) (value < 0 ? value - 0.5 : value + 0.5);
            }
            windows[i] = new Window(start, fixed);
        }
        return windows;
    }

    private static double cubic(double value) {
        double a = -0.5;
        double x = Math.abs(value);
        if (x < 1) {
            return ((a + 2) * x - (a + 3)) * x * x + 1;
        }
        return x < 2 ? (((x - 5) * x + 8) * x - 4) * a : 0;
    }
}
