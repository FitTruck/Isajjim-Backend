package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.opencv.opencv_core.Mat;

/** 겹친 두 사진의 픽셀별 밝기 차이. 한쪽 사진에만 있는 자리는 255다. */
record PixelDifference(int width, int height, byte[] values, double mean) {

    /** covered가 0인 자리는 비교할 픽셀이 없으므로 가장 큰 차이로 본다. */
    static PixelDifference of(Mat errors, Mat covered) {
        byte[] values = new byte[Math.toIntExact(errors.total())];
        byte[] visible = new byte[values.length];
        errors.data().get(values);
        covered.data().get(visible);
        long sum = 0;
        for (int i = 0; i < values.length; i++) {
            if (visible[i] == 0) {
                values[i] = (byte) 255;
            }
            sum += values[i] & 0xFF;
        }
        return new PixelDifference(errors.cols(), errors.rows(), values, (double) sum / values.length);
    }

    boolean isSameWithin(BoundingBox box) {
        int left = (int) Math.rint(box.left());
        int top = (int) Math.rint(box.top());
        int right = (int) Math.rint(box.right());
        int bottom = (int) Math.rint(box.bottom());
        if (left < 0 || top < 0 || right > width || bottom > height || right - left < 6 || bottom - top < 6) {
            return false;
        }
        long sum = 0;
        long changed = 0;
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                int value = values[y * width + x] & 0xFF;
                sum += value;
                if (value > 20) {
                    changed++;
                }
            }
        }
        double count = (double) (right - left) * (bottom - top);
        return sum / count <= 5 && changed / count <= 0.04;
    }
}
