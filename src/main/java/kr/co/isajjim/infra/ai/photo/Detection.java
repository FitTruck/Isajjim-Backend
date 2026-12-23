package kr.co.isajjim.infra.ai.photo;

import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;

/** 사진 한 장에서 찾은 물건. 세 변 중 하나라도 모르면 size는 null이다. */
record Detection(FurnitureLabel label, double confidence, BoundingBox box, Size size) {

    /** mm 단위의 가로, 깊이, 높이 */
    record Size(double width, double depth, double height) {}

    boolean measured() {
        return size != null;
    }
}
