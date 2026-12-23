package kr.co.isajjim.infra.ai.photo;

/** 사진 픽셀 좌표의 사각형. */
record BoundingBox(double left, double top, double right, double bottom) {

    double width() {
        return right - left;
    }

    double height() {
        return bottom - top;
    }

    double area() {
        return Math.max(0, width()) * Math.max(0, height());
    }

    double overlapWidth(BoundingBox other) {
        return Math.max(0, Math.min(right, other.right) - Math.max(left, other.left));
    }

    double overlapHeight(BoundingBox other) {
        return Math.max(0, Math.min(bottom, other.bottom) - Math.max(top, other.top));
    }

    double overlap(BoundingBox other) {
        return overlapWidth(other) * overlapHeight(other);
    }

    BoundingBox union(BoundingBox other) {
        return new BoundingBox(Math.min(left, other.left), Math.min(top, other.top),
                Math.max(right, other.right), Math.max(bottom, other.bottom));
    }

    BoundingBox scale(double x, double y) {
        return new BoundingBox(left * x, top * y, right * x, bottom * y);
    }

    /** 각 변을 안쪽으로 옮긴다. 음수면 바깥쪽으로 넓힌다. */
    BoundingBox inset(double x, double y) {
        return new BoundingBox(left + x, top + y, right - x, bottom - y);
    }

    boolean contains(double x, double y) {
        return x >= left && x <= right && y >= top && y <= bottom;
    }
}
