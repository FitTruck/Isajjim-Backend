package kr.co.isajjim.global.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class ContactMaskerTest {

    @DisplayName("연락처와 계좌번호를 가린다.")
    @ParameterizedTest
    @ValueSource(strings = {
            "010-1234-5678", "01012345678", "010 1234 5678", "010.1234.5678", "0 1 0 1 2 3 4 5 6 7 8", "０１０-１２３４-５６７８",
            "공일공일이삼사오육칠팔", "공일공-1234-5678", "+82 10-1234-5678", "+821012345678", "011-234-5678",
            "02-123-4567", "02)1234-5678", "0311234567", "070-1234-5678", "0507-1234-5678", "1588-1234",
            "123-456-789012", "110-123-456789", "3333-01-1234567", "12345678901234",
            "partner@example.com", "https://open.kakao.com/o/abc123", "카톡 아이디 move_24", "카카오톡 ID: move24",
            "국민 123456-04-123456, 홍길동", "계좌,123456789012,입금", "1002-123-456789,신한", "신한 110 123 456789",
            "국민은행 123456 04 123456 홍길동", "계좌 1002.123.456789", "110–123–456789", "신한 110 123 456789 100000원",
            "010:1234:5678", "010ㅡ1234ㅡ5678", "010–1234–5678", "010*1234*5678",
            "카톡 move24", "kakao id move24", "카카오톡 아이디 알려드릴게요 move24", "OPEN.KAKAO.COM/o/abc123"
    })
    void masksContacts(String contact) {
        String masked = ContactMasker.mask("연락은 " + contact + " 으로 주세요");
        assertThat(masked).startsWith("연락은 ").contains("[가려짐]").endsWith(" 으로 주세요")
                .doesNotContain("5678", "4567", "1234", "move", "abc123", "partner");
    }

    @DisplayName("날짜, 금액, 주소, 가구 치수는 가리지 않는다.")
    @ParameterizedTest
    @ValueSource(strings = {
            "2027-01-05 오전 10:30에 갈게요", "2027.01.05 1000000원입니다", "2027-01-05~2027-01-06 중에 골라주세요",
            "총 1,250,000원이고 사다리차는 150000원", "1500-2000 정도", "서울 강남구 테헤란로 123-45 101동 1204호",
            "침대 2000x1500x450, 냉장고 910/920/1790", "이사 인원 3명, 1톤 2대", "12월 24일 0시부터 10시까지",
            "예산 800000-1200000", "1500000-2000000원 사이", "20270105-20270106", "01:00~02:00, 100만원",
            "계좌로 2027.01.05 1000000원 보낼게요", "국민은행 근처 2027-01-05 10시", "카톡으로 사진 3장 보냈어요", "카톡 아이디 없어요 2027년"
    })
    void keepsOrdinaryText(String text) {
        assertThat(ContactMasker.mask(text)).isEqualTo(text);
    }

    @DisplayName("일부러 만든 긴 입력도 금방 처리한다.")
    @ParameterizedTest
    @ValueSource(strings = {"0", "1-", "010 ", "0 1 0 ", "a.", "a@a.", "카톡 a", "계좌 ", "신한 1 ", "12 ", "은행12.", "공", "ㅡ1"})
    void handlesLongInputQuickly(String unit) {
        String text = unit.repeat(2000).substring(0, 2000);
        assertTimeout(Duration.ofSeconds(1), () -> ContactMasker.mask(text));
    }

    @DisplayName("가린 글은 원래보다 길어지지 않고, 빈 값은 그대로 둔다.")
    @Test
    void neverGrows() {
        String shortest = "a@b.co ".repeat(285);
        assertThat(ContactMasker.mask(shortest)).hasSizeLessThanOrEqualTo(shortest.length());
        assertThat(ContactMasker.mask(null)).isNull();
    }
}
