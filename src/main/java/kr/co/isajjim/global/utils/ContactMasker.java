package kr.co.isajjim.global.utils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 예약 전에 앱 밖에서 거래하지 않도록 연락처와 계좌번호를 가린다.
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ContactMasker {

    private static final String MASK = "[가려짐]";
    private static final int MIN_ACCOUNT_DIGITS = 10;
    private static final int MAX_ACCOUNT_DIGITS = 16;

    // "2027-01-05"처럼 날짜 중간의 01을 전화번호의 시작으로 보지 않는다.
    private static final String START = "(?<!\\d)(?<!\\d[-./])";
    private static final String GAP = "[\\s\\-–—ㅡ.,_/()~·*]{0,3}";
    private static final String DIGIT = "[\\p{Nd}공영일이삼사오육륙칠팔구]";
    private static final String MESSENGER = "(?:카카오톡|카톡|kakao|라인|텔레그램)\\s{0,3}";

    private static final Pattern CONTACT = Pattern.compile(String.join("|",
            // 휴대전화. 010 1234 5678, 0.1.0.1.2.3.4.5.6.7.8, 공일공일이삼사오육칠팔
            START + "[0０공영]" + GAP + "[1１일]" + GAP + "[016-9０１６-９공영일육륙칠팔구]"
                    + "(?:" + GAP + DIGIT + "){7,8}(?!\\d)",
            // 콜론은 "01:00~02:00" 같은 시간과 헷갈리지 않게 이 모양만 본다.
            START + "01[016-9]:\\d{3,4}:\\d{4}(?!\\d)",
            "(?<!\\d)\\+?82" + GAP + "0?1[016-9](?:" + GAP + "\\d){7,8}(?!\\d)",
            // 지역번호, 070, 050, 대표번호
            START + "0(?:2|[3-6]\\d|70|50\\d)[-. )]{0,2}\\d{3,4}[-. ]{0,2}\\d{4}(?!\\d)",
            START + "(?:15(?:22|44|66|77|88|99)|16(?:44|55|61|66|68|70|88)|18(?:11|33|55|77|99))[-. ]?\\d{4}(?!\\d)",
            // 이메일, 메신저. "아이디"라는 말이 없으면 영문과 숫자를 섞은 단어만 아이디로 본다.
            "[a-z0-9._%+-]{1,64}@[a-z0-9-]{1,63}(?:\\.[a-z0-9-]{1,63}){1,4}",
            "(?:open|pf)\\.kakao\\.com/\\S+",
            MESSENGER + "(?:아이디|id)[^a-z0-9\\n]{0,15}(?=[0-9._-]{0,39}[a-z])[a-z0-9._-]{3,40}",
            MESSENGER + "[:：]?\\s{0,3}(?=[a-z._-]{0,39}\\d|\\d{1,39}[a-z])(?=[0-9._-]{0,39}[a-z])[a-z0-9._-]{4,40}"),
            Pattern.CASE_INSENSITIVE);

    // 자릿수는 구분자를 빼고 센다. "1,250,000"의 쉼표는 금액으로 보고, 번호 뒤에 온 쉼표는 문장으로 본다.
    private static final Pattern NUMBER = Pattern.compile(
            "(?<!\\d)(?<!\\d[,.])\\d{1,20}(?:[-–—ㅡ]\\d{1,20}){0,5}(?!\\d|,\\d)");

    // 은행이나 계좌라는 말 뒤에서는 빈칸이나 점으로 나눈 번호도 본다.
    private static final Pattern BANK_NUMBER = Pattern.compile(
            "(?<=(?:계좌|은행|국민|신한|농협|카뱅|카카오뱅크|토스뱅크|새마을금고|우체국)[^\\d\\n]{0,10})"
                    + "(?<!\\d)\\d{2,14}(?:[-–—ㅡ. ]{1,3}\\d{2,14}){1,4}(?!\\d)");
    private static final Pattern DATE = Pattern.compile("20\\d{2}[-. ]{1,3}\\d{1,2}[-. ]{1,3}\\d{1,2}.*|(?:20\\d{6}\\D?){2}");
    private static final Pattern AMOUNT_RANGE = Pattern.compile("\\d+000\\D{1,3}\\d+000");
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    public static String mask(String text) {
        if (text == null) {
            return null;
        }
        String masked = CONTACT.matcher(text).replaceAll(MASK);
        masked = BANK_NUMBER.matcher(masked).replaceAll(match -> maskAccountPrefix(match.group()));
        return NUMBER.matcher(masked).replaceAll(match -> isAccount(match.group()) ? MASK : match.group());
    }

    // "110 123 456789 100000원"처럼 번호 뒤에 금액이 이어지면 계좌번호까지만 가린다.
    private static String maskAccountPrefix(String numbers) {
        if (isDateOrAmount(numbers)) {
            return numbers;
        }
        int digits = 0;
        Matcher part = DIGITS.matcher(numbers);
        while (part.find()) {
            digits += part.end() - part.start();
            if (digits >= MIN_ACCOUNT_DIGITS) {
                return digits <= MAX_ACCOUNT_DIGITS ? MASK + numbers.substring(part.end()) : numbers;
            }
        }
        return numbers;
    }

    private static boolean isAccount(String number) {
        long digits = number.chars().filter(Character::isDigit).count();
        return digits >= MIN_ACCOUNT_DIGITS && digits <= MAX_ACCOUNT_DIGITS && !isDateOrAmount(number);
    }

    private static boolean isDateOrAmount(String number) {
        return DATE.matcher(number).matches() || AMOUNT_RANGE.matcher(number).matches();
    }
}
