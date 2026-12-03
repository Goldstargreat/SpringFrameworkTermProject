package kr.ac.kopo.gnuyog.goldstarmall.domain;

import java.util.List;

// 결제 수단 종류 : 신용카드, 직불카드, 계좌
// 실제 결제(카드사/은행 연동) 기능은 없고, 회원이 등록해 둔 수단 중 하나를 골라 주문하는 시연용이다
public enum PaymentType {

    CREDIT_CARD("신용카드"),
    DEBIT_CARD("직불카드"),
    BANK_ACCOUNT("계좌");

    // 카드사 목록 (신용카드, 직불카드에서 고른다)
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

    // 카드인지 (신용카드, 직불카드)
    public boolean isCard() {
        return this != BANK_ACCOUNT;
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
