package kr.co.isajjim.infra.ai.photo;

import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.infra.ai.photo.Detection.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 겹치는 두 사진에서 같은 물건을 찾는다. 확실하지 않으면 서로 다른 물건으로 둔다. */
final class ViewMatcher {

    /** 왼쪽과 오른쪽 사진에서 같은 물건의 순번 */
    record Match(int left, int right) {}

    private final List<Detection> left;
    private final List<Detection> right;
    private final ViewFeatures a;
    private final ViewFeatures b;
    private final Alignment alignment;
    private final PixelDifference difference;
    private final boolean closeCopy;
    private final boolean confirmFootprint;

    private ViewMatcher(List<Detection> left, List<Detection> right, ViewFeatures a, ViewFeatures b,
                        Alignment alignment, boolean confirmFootprint) {
        this.left = left;
        this.right = right;
        this.a = a;
        this.b = b;
        this.alignment = alignment;
        this.confirmFootprint = confirmFootprint;
        this.difference = alignment.difference(a, b);
        this.closeCopy = difference != null && alignment.source().length >= 25 && difference.mean() <= 3;
    }

    static List<Match> match(List<Detection> left, List<Detection> right, ViewFeatures a, ViewFeatures b) {
        return match(left, right, a, b, false);
    }

    /** 나뉘어 잡힌 조각을 합친 영역이 다른 사진의 물건 하나와 일치하는지 더 엄격하게 확인한다. */
    static boolean confirmsWhole(Detection whole, Detection merged, ViewFeatures a, ViewFeatures b) {
        return !match(List.of(whole), List.of(merged), a, b, true).isEmpty();
    }

    private static List<Match> match(List<Detection> left, List<Detection> right, ViewFeatures a, ViewFeatures b,
                                     boolean confirmFootprint) {
        boolean sharesKind = left.stream().anyMatch(one -> right.stream().anyMatch(other -> sameKind(one, other)));
        Alignment alignment = sharesKind ? Alignment.between(a, b) : null;
        if (alignment == null) {
            return List.of();
        }
        ViewMatcher matcher = new ViewMatcher(left, right, a, b, alignment, confirmFootprint);
        return confirmFootprint && !matcher.closeCopy ? List.of() : matcher.distinctMatches();
    }

    private List<Match> distinctMatches() {
        List<Match> matches = new ArrayList<>();
        Map<Integer, Integer> claims = new HashMap<>();
        for (int i = 0; i < left.size(); i++) {
            List<Integer> candidates = candidates(left.get(i));
            if (candidates.size() == 1) {
                matches.add(new Match(i, candidates.get(0)));
                claims.merge(candidates.get(0), 1, Integer::sum);
            }
        }
        // 의자 두 개가 한 의자와 짝지어지면 어느 쪽인지 알 수 없으므로 합치지 않는다.
        return matches.stream().filter(match -> claims.get(match.right()) == 1).toList();
    }

    private List<Integer> candidates(Detection item) {
        BoundingBox box = a.project(item.box());
        if (Math.min(box.width(), box.height()) <= 0) {
            return List.of();
        }
        // 같은 방이라는 것만으로는 부족하다. 물건 안쪽과 주변에 각각 근거가 있어야 한다.
        BoundingBox inner = box.inset(0.1 * box.width(), 0.1 * box.height());
        if (difference == null && count(alignment.source(), inner) < 5) {
            return List.of();
        }
        BoundingBox projected = alignment.project(box);
        List<Integer> candidates = new ArrayList<>();
        for (int j = 0; j < right.size(); j++) {
            if (isSameItem(item, right.get(j), box, projected, b.project(right.get(j).box()))) {
                candidates.add(j);
            }
        }
        return candidates;
    }

    private boolean isSameItem(Detection item, Detection other, BoundingBox box, BoundingBox projected,
                               BoundingBox target) {
        double overlap = projected.overlap(target);
        double union = target.width() * target.height() + projected.area() - overlap;
        if (!sameKind(item, other) || overlap <= 0 || overlap < 0.55 * union
                || item.label() != other.label() && overlap < 0.85 * union) {
            return false;
        }
        BoundingBox core = target.inset(0.1 * target.width(), 0.1 * target.height());
        if (!consistentSize(item.size(), other.size()) && !(isSoft(item) && closeCopy && overlap >= 0.65 * union
                && samePixels(core))) {
            return false;
        }
        if (confirmFootprint && !confirmsFootprint(other.label(), target, projected, overlap / union)) {
            return false;
        }
        return hasSurroundingEvidence(box, target)
                && (hasTexture(box, core) || isUnchanged(projected, target, core, overlap, union));
    }

    private boolean hasSurroundingEvidence(BoundingBox box, BoundingBox target) {
        BoundingBox outerSource = box.inset(-0.1 * box.width(), -0.1 * box.height());
        BoundingBox outerTarget = target.inset(-0.1 * target.width(), -0.1 * target.height());
        int outside = 0;
        for (int i = 0; i < alignment.source().length; i++) {
            if (!contains(outerSource, alignment.source()[i]) && !contains(outerTarget, alignment.target()[i])) {
                outside++;
            }
        }
        return outside >= 6;
    }

    /** 대응점이 물건 안에 고르게 퍼져 있는지 본다. */
    private boolean hasTexture(BoundingBox box, BoundingBox core) {
        BoundingBox inner = box.inset(0.1 * box.width(), 0.1 * box.height());
        List<float[]> common = new ArrayList<>();
        for (int i = 0; i < alignment.source().length; i++) {
            if (contains(inner, alignment.source()[i]) && contains(core, alignment.target()[i])) {
                common.add(alignment.source()[i]);
            }
        }
        return common.size() >= 5
                && spread(common, 0) >= 0.18 * box.width()
                && spread(common, 1) >= 0.18 * box.height();
    }

    /** 무늬가 없는 물건은 겹치는 비율과 픽셀이 그대로인지로 판단한다. */
    private boolean isUnchanged(BoundingBox projected, BoundingBox target, BoundingBox core, double overlap,
                                double union) {
        double smaller = Math.min(target.width() * target.height(), projected.area());
        boolean nested = closeCopy && overlap >= 0.95 * smaller;
        return overlap >= (nested ? 0.65 : 0.75) * union && samePixels(core);
    }

    private boolean confirmsFootprint(FurnitureLabel label, BoundingBox target, BoundingBox projected, double iou) {
        if (iou < 0.7 || !samePixels(target)) {
            return false;
        }
        if (label != FurnitureLabel.SOFA) {
            return true;
        }
        // 소파 끝에 붙은 의자가 한 변만 늘린 경우를 거른다.
        double maxX = 0.1 * projected.width();
        double maxY = 0.1 * projected.height();
        return iou >= 0.85
                && Math.abs(target.left() - projected.left()) <= maxX
                && Math.abs(target.right() - projected.right()) <= maxX
                && Math.abs(target.top() - projected.top()) <= maxY
                && Math.abs(target.bottom() - projected.bottom()) <= maxY;
    }

    private boolean samePixels(BoundingBox box) {
        return difference != null && difference.isSameWithin(box);
    }

    private static boolean sameKind(Detection one, Detection other) {
        return one.label().matchKind() == other.label().matchKind();
    }

    private static boolean isSoft(Detection item) {
        return item.label() == FurnitureLabel.CUSHION || item.label() == FurnitureLabel.PILLOW;
    }

    private static boolean consistentSize(Size one, Size other) {
        // 사진마다 가로와 깊이가 뒤바뀔 수 있다.
        return one == null || other == null
                || (similar(Math.min(one.width(), one.depth()), Math.min(other.width(), other.depth()))
                && similar(Math.max(one.width(), one.depth()), Math.max(other.width(), other.depth()))
                && similar(one.height(), other.height()));
    }

    private static boolean similar(double one, double other) {
        return Math.max(one, other) <= Math.min(one, other) * 1.25;
    }

    private static int count(float[][] points, BoundingBox box) {
        int count = 0;
        for (float[] point : points) {
            if (contains(box, point)) {
                count++;
            }
        }
        return count;
    }

    private static boolean contains(BoundingBox box, float[] point) {
        return box.contains(point[0], point[1]);
    }

    private static double spread(List<float[]> points, int axis) {
        List<Float> values = points.stream().map(point -> point[axis]).toList();
        return Collections.max(values) - Collections.min(values);
    }
}
