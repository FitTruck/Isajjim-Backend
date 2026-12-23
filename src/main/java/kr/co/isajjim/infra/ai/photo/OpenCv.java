package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.javacpp.Loader;
import org.bytedeco.opencv.global.opencv_calib3d;
import org.bytedeco.opencv.global.opencv_imgcodecs;

/** 사진 비교에 필요한 OpenCV 라이브러리를 불러온다. 리눅스에서는 이 라이브러리가 쓰는 GTK 2를 따로 설치해야 한다. */
final class OpenCv {

    private OpenCv() {}

    /** 라이브러리를 쓸 수 없으면 첫 사진이 아니라 서버를 시작할 때 실패한다. */
    static void load() {
        // 기본값은 프로세스 전체 메모리가 힙 크기의 두 배를 넘으면 오류를 낸다. 한도는 컨테이너에서 정한다.
        System.setProperty("org.bytedeco.javacpp.maxPhysicalBytes", "0");
        try {
            Loader.load(opencv_calib3d.class);
            Loader.load(opencv_imgcodecs.class);
        } catch (UnsatisfiedLinkError e) {
            throw new IllegalStateException("OpenCV를 불러올 수 없습니다. 리눅스에서는 libgtk2.0-0t64 패키지가 필요합니다.", e);
        }
    }
}
