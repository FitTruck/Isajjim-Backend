package kr.co.isajjim.infra.ai.photo;

import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_core.Size;

import java.util.Random;

import static org.bytedeco.opencv.global.opencv_core.CV_8UC3;
import static org.bytedeco.opencv.global.opencv_imgcodecs.imencode;
import static org.bytedeco.opencv.global.opencv_imgproc.*;

/** 실제 사진 없이 사진 비교를 검증하기 위해 무늬가 있는 방 사진을 만든다. */
final class TestPhotos {

    static final int WIDTH = 800;
    static final int HEIGHT = 600;

    private TestPhotos() {}

    /** seed가 같으면 같은 방이다. */
    static Mat room(long seed) {
        OpenCv.load();
        byte[] noise = new byte[256 * 192 * 3];
        new Random(seed).nextBytes(noise);
        Mat room = new Mat();
        try (BytePointer pointer = new BytePointer(noise); Mat small = new Mat(192, 256, CV_8UC3, pointer);
             Size size = new Size(WIDTH, HEIGHT)) {
            resize(small, room, size, 0, 0, INTER_CUBIC);
        }
        return room;
    }

    /** 압축과 크기 조절을 거쳐도 실제 사진처럼 무늬가 남도록 부드럽게 만든다. */
    static Mat smoothRoom(long seed, double sigma) {
        Mat room = room(seed);
        try (Size window = new Size(0, 0)) {
            GaussianBlur(room, room, window, sigma);
        }
        return room;
    }

    static Mat crop(Mat photo, int left, int top, int right, int bottom) {
        try (Rect area = new Rect(left, top, right - left, bottom - top); Mat view = new Mat(photo, area)) {
            return view.clone();
        }
    }

    static byte[] file(Mat photo, String extension) {
        try (BytePointer encoded = new BytePointer()) {
            imencode(extension, photo, encoded);
            byte[] file = new byte[Math.toIntExact(encoded.limit())];
            encoded.get(file);
            return file;
        }
    }

    static byte[] png(Mat photo) {
        return file(photo, ".png");
    }
}
