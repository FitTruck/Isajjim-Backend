package kr.co.isajjim.infra.ai.photo;

/** 사진 분석 실패. 메시지는 로그에 남으므로 사진 주소나 모델 응답 본문을 넣지 않는다. */
class PhotoAnalysisException extends RuntimeException {

    PhotoAnalysisException(String message) {
        super(message);
    }
}
