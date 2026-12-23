package kr.co.isajjim.infra.ai.domain.constant;

/** 사진 분석을 수행하는 곳. {@code infra.ai.mode}로 고른다. */
public enum AiMode {
    /** 이 서버가 Gemini API를 직접 호출한다. */
    GEMINI,
    /** 외부 AI 서버(Isajjim-AI)에 요청하고 콜백을 받는다. */
    SERVER,
    /** 외부 호출 없이 고정된 가구를 돌려준다. */
    MOCK
}
