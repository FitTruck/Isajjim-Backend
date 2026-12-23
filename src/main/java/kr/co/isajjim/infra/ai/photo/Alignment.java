package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.javacpp.DoublePointer;
import org.bytedeco.javacpp.FloatPointer;
import org.bytedeco.opencv.opencv_core.DMatch;
import org.bytedeco.opencv.opencv_core.DMatchVectorVector;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Scalar;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_features2d.BFMatcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.bytedeco.opencv.global.opencv_calib3d.RANSAC;
import static org.bytedeco.opencv.global.opencv_calib3d.estimateAffinePartial2D;
import static org.bytedeco.opencv.global.opencv_core.*;
import static org.bytedeco.opencv.global.opencv_imgproc.*;

/** 한 사진을 다른 사진 위에 겹치는 변환과 그 근거가 된 대응점. */
final class Alignment {

    private static final int MIN_POINTS = 12;
    private static final double RATIO = 0.72;

    /** 두 사진의 특징점 순번 */
    private record Pair(int query, int train, float distance) {}

    private final double[] matrix;
    private final float[][] source;
    private final float[][] target;

    private Alignment(double[] matrix, float[][] source, float[][] target) {
        this.matrix = matrix;
        this.source = source;
        this.target = target;
    }

    /** 겹친다는 근거가 부족하면 null */
    static Alignment between(ViewFeatures a, ViewFeatures b) {
        if (Math.min(a.points().length, b.points().length) < MIN_POINTS) {
            return null;
        }
        List<Pair> pairs = distinctMatches(a, b);
        if (pairs.size() < MIN_POINTS) {
            return null;
        }
        try (Mat from = points(pairs.stream().map(pair -> a.points()[pair.query()]).toList());
             Mat to = points(pairs.stream().map(pair -> b.points()[pair.train()]).toList());
             Mat mask = new Mat();
             Mat transform = estimateAffinePartial2D(from, to, mask, RANSAC, 1.5, 2000, 0.99, 10)) {
            if (transform.empty() || countNonZero(mask) < Math.max(MIN_POINTS, 0.5 * pairs.size())) {
                return null;
            }
            byte[] accepted = new byte[pairs.size()];
            mask.data().get(accepted);
            List<float[]> source = new ArrayList<>();
            List<float[]> target = new ArrayList<>();
            for (int i = 0; i < accepted.length; i++) {
                if (accepted[i] != 0) {
                    source.add(a.points()[pairs.get(i).query()]);
                    target.add(b.points()[pairs.get(i).train()]);
                }
            }
            double[] matrix = new double[6];
            new DoublePointer(transform.data()).get(matrix);
            return new Alignment(matrix, source.toArray(float[][]::new), target.toArray(float[][]::new));
        }
    }

    /** 대상 사진의 특징점마다 가장 가까운 대응 하나만 남긴다. */
    private static List<Pair> distinctMatches(ViewFeatures a, ViewFeatures b) {
        try (BFMatcher matcher = new BFMatcher(); DMatchVectorVector nearest = new DMatchVectorVector()) {
            matcher.knnMatch(a.descriptors(), b.descriptors(), nearest, 2);
            Map<Integer, Pair> unique = new LinkedHashMap<>();
            for (long i = 0; i < nearest.size(); i++) {
                DMatch best = nearest.get(i).get(0);
                if (best.distance() < RATIO * nearest.get(i).get(1).distance()) {
                    unique.merge(best.trainIdx(), new Pair(best.queryIdx(), best.trainIdx(), best.distance()),
                            (previous, next) -> next.distance() < previous.distance() ? next : previous);
                }
            }
            return List.copyOf(unique.values());
        }
    }

    private static Mat points(List<float[]> values) {
        float[] flat = new float[values.size() * 2];
        for (int i = 0; i < values.size(); i++) {
            flat[2 * i] = values.get(i)[0];
            flat[2 * i + 1] = values.get(i)[1];
        }
        Mat points = new Mat(values.size(), 1, CV_32FC2);
        new FloatPointer(points.data()).put(flat);
        return points;
    }

    float[][] source() {
        return source;
    }

    float[][] target() {
        return target;
    }

    /** 변환한 사각형을 감싸는 축 정렬 사각형 */
    BoundingBox project(BoundingBox box) {
        double[] xs = {box.left(), box.right(), box.left(), box.right()};
        double[] ys = {box.top(), box.bottom(), box.bottom(), box.top()};
        double left = Double.POSITIVE_INFINITY;
        double top = Double.POSITIVE_INFINITY;
        double right = Double.NEGATIVE_INFINITY;
        double bottom = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < xs.length; i++) {
            double x = matrix[0] * xs[i] + matrix[1] * ys[i] + matrix[2];
            double y = matrix[3] * xs[i] + matrix[4] * ys[i] + matrix[5];
            left = Math.min(left, x);
            top = Math.min(top, y);
            right = Math.max(right, x);
            bottom = Math.max(bottom, y);
        }
        return new BoundingBox(left, top, right, bottom);
    }

    /** 두 사진이 거의 같은 장면이면 겹친 자리의 픽셀 차이를, 아니면 null을 돌려준다. */
    PixelDifference difference(ViewFeatures a, ViewFeatures b) {
        try (Mat transform = new Mat(2, 3, CV_64F);
             Size size = b.color().size();
             Scalar black = new Scalar(0);
             Mat ones = new Mat(a.color().rows(), a.color().cols(), CV_8UC1, new Scalar(1));
             Mat covered = new Mat();
             Mat warped = new Mat();
             Mat delta = new Mat();
             Mat errors = new Mat()) {
            new DoublePointer(transform.data()).put(matrix);
            warpAffine(ones, covered, transform, size, INTER_NEAREST, BORDER_CONSTANT, black);
            if (countNonZero(covered) < 0.5 * Math.min(covered.total(), ones.total())) {
                return null;
            }
            warpAffine(a.color(), warped, transform, size, INTER_LINEAR, BORDER_CONSTANT, black);
            absdiff(warped, b.color(), delta);
            cvtColor(delta, errors, COLOR_RGB2GRAY);
            return mean(errors, covered).get(0) > 5 ? null : PixelDifference.of(errors, covered);
        }
    }
}
