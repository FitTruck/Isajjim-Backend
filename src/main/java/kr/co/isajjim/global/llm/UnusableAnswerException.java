package kr.co.isajjim.global.llm;

/** 형식이나 값이 잘못된 답변. 다른 모델은 올바르게 답할 수 있다. 메시지는 로그에 남으므로 답변 본문을 넣지 않는다. */
public class UnusableAnswerException extends RuntimeException {

    public UnusableAnswerException(String message) {
        super(message);
    }
}
