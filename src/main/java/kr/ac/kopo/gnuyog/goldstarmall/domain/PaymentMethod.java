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
// 회원이 마이페이지에서 등록한 신용카드 / 직불카드 / 계좌 하나가 한 줄이다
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

    // 종류 : 신용카드, 직불카드, 계좌
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentType type;

    // 카드사 또는 은행 (예: 신한카드, KB국민은행)
    @Column(nullable = false, length = 20)
    private String company;

    // 카드번호 / 계좌번호 끝 4자리
    @Column(nullable = false, length = 4)
    private String lastDigits;

    // 등록 일시
    private LocalDateTime createdAt;

    public PaymentMethod() {
    }

    // 화면과 주문에 보여 줄 이름 (예: 신한카드 신용카드 ****1234, KB국민은행 계좌 ****5678)
    public String getDisplayName() {
        return company + " " + type.getLabel() + " ****" + lastDigits;
    }

    // ===== getter / setter =====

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
