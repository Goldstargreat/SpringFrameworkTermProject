package kr.ac.kopo.gnuyog.goldstarmall.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

// 결제 수단 엔티티 : payment_methods 테이블
// 회원이 마이페이지에서 등록한 신용카드 / 체크카드 / 하이브리드카드 / 계좌 하나가 한 줄이다
// 실제 카드사 / 은행과 연결하지 않으므로, 등록할 때 입력한 한도 / 잔액으로 결제를 승인하거나 거절한다 (PaymentType 참고)
// 카드번호 / 계좌번호 전체는 저장하지 않고 끝 4자리만 저장한다 (실제 쇼핑몰도 번호 전체를 직접 보관하지 않는다)
// 카드의 CVC, 카드 비밀번호 앞 2자리는 등록할 때 형식만 검사하고 저장하지 않는다 (유효기간은 받지 않는다)
@Entity
@Table(name = "payment_methods")
public class PaymentMethod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 회원 1명 : 결제 수단 N개
    @ManyToOne
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    // 종류 : 신용카드, 체크카드, 하이브리드카드, 계좌
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentType type;

    // 카드사 또는 은행 (예: 신한카드, KB국민은행)
    @Column(nullable = false, length = 20)
    private String company;

    // 카드번호 / 계좌번호 끝 4자리
    @Column(nullable = false, length = 4)
    private String lastDigits;

    // 잔액 : 체크카드, 하이브리드카드, 계좌 (신용카드는 쓰지 않는다)
    // 이 기능이 생기기 전에 등록한 수단은 비어 있을(null) 수 있어서, getBalance() 에서 0 으로 본다
    private Integer balance;

    // 신용 한도 : 신용카드는 등록할 때 입력, 하이브리드카드는 30만원으로 정해져 있다 (체크카드, 계좌는 쓰지 않는다)
    private Integer creditLimit;

    // 이번 달에 쓴 신용 금액 : 결제하면 늘고, 환불하면 줄어든다 (한도 - 쓴 금액 = 남은 한도)
    private Integer creditUsed;

    // 등록 일시
    private LocalDateTime createdAt;

    public PaymentMethod() {
    }

    // 화면과 주문에 보여 줄 이름 (예: 신한카드 신용카드 ****1234, KB국민은행 계좌 ****5678)
    public String getDisplayName() {
        return company + " " + type.getLabel() + " ****" + lastDigits;
    }

    // ===== 한도 / 잔액 =====

    // 남은 신용 한도 (신용 한도가 없는 수단은 0)
    public int getRemainingCredit() {
        if (!type.isUsesCredit()) {
            return 0;
        }
        return Math.max(0, getCreditLimit() - getCreditUsed());
    }

    // 지금 결제할 수 있는 금액 : 남은 잔액 + 남은 신용 한도
    public int getAvailableAmount() {
        int amount = getRemainingCredit();
        if (type.isUsesBalance()) {
            amount = amount + getBalance();
        }
        return amount;
    }

    // ===== getter / setter =====

    public int getBalance() {
        return balance == null ? 0 : balance;
    }

    public void setBalance(Integer balance) {
        this.balance = balance;
    }

    public int getCreditLimit() {
        return creditLimit == null ? 0 : creditLimit;
    }

    public void setCreditLimit(Integer creditLimit) {
        this.creditLimit = creditLimit;
    }

    public int getCreditUsed() {
        return creditUsed == null ? 0 : creditUsed;
    }

    public void setCreditUsed(Integer creditUsed) {
        this.creditUsed = creditUsed;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Member getMember() {
        return member;
    }

    public void setMember(Member member) {
        this.member = member;
    }

    public PaymentType getType() {
        return type;
    }

    public void setType(PaymentType type) {
        this.type = type;
    }

    public String getCompany() {
        return company;
    }

    public void setCompany(String company) {
        this.company = company;
    }

    public String getLastDigits() {
        return lastDigits;
    }

    public void setLastDigits(String lastDigits) {
        this.lastDigits = lastDigits;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
