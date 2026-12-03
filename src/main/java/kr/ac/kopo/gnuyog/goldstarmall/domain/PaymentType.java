package kr.ac.kopo.gnuyog.goldstarmall.domain;

import java.util.List;

// 결제 수단 종류 : 신용카드, 체크카드, 하이브리드카드, 계좌
// 실제 결제(카드사/은행 연동) 기능은 없고, 등록할 때 입력한 한도 / 잔액으로 결제를 승인하거나 거절하는 시연용이다
//  - 신용카드     : 한도까지 결제 (넘으면 "한도 초과")
//  - 체크카드     : 연결 계좌 잔액까지 결제 (넘으면 "잔액 부족")
//  - 하이브리드카드 : 체크카드에 신용 한도 30만원을 붙인 카드. 잔액으로 먼저 내고, 모자란 만큼은 신용 한도로 결제
//                  (잔액 + 남은 신용 한도를 넘으면 거절)
//  - 계좌         : 잔액까지 결제 (넘으면 "잔액 부족")
public enum PaymentType {

    CREDIT_CARD("신용카드"),
    // DB 에 저장되는 값은 DEBIT_CARD 그대로 두고, 화면에 보이는 이름만 체크카드로 쓴다
    DEBIT_CARD("체크카드"),
    HYBRID_CARD("하이브리드카드"),
    BANK_ACCOUNT("계좌");

    // 하이브리드카드의 신용 한도 (정해진 값, 회원이 바꿀 수 없다)
    public static final int HYBRID_CREDIT_LIMIT = 300_000;

    // 카드사 목록 (신용카드, 체크카드, 하이브리드카드에서 고른다)
    public static final List<String> CARD_COMPANIES = List.of(
            "신한카드", "삼성카드", "현대카드", "KB국민카드", "롯데카드", "하나카드", "우리카드", "BC카드", "NH농협카드");

    // 은행 목록 (계좌에서 고른다)
    public static final List<String> BANKS = List.of(
            "KB국민은행", "신한은행", "우리은행", "하나은행", "NH농협은행", "IBK기업은행", "카카오뱅크", "토스뱅크", "케이뱅크");

    // 화면에 보여 줄 한글 이름
    private final String label;

    PaymentType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    // 카드인지 (신용카드, 체크카드, 하이브리드카드)
    public boolean isCard() {
        return this != BANK_ACCOUNT;
    }

    // 신용 한도가 있는지 (신용카드, 하이브리드카드)
    public boolean isUsesCredit() {
        return this == CREDIT_CARD || this == HYBRID_CARD;
    }

    // 잔액이 있는지 (체크카드, 하이브리드카드, 계좌)
    public boolean isUsesBalance() {
        return this != CREDIT_CARD;
    }

    // 고를 수 있는 카드사 / 은행 목록
    public List<String> getCompanies() {
        if (isCard()) {
            return CARD_COMPANIES;
        }
        return BANKS;
    }

    // 번호 이름 : 카드는 "카드번호", 계좌는 "계좌번호" (오류 문구에 쓴다)
    public String getNumberName() {
        if (isCard()) {
            return "카드번호";
        }
        return "계좌번호";
    }
}
