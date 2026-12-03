package kr.ac.kopo.gnuyog.goldstarmall.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import kr.ac.kopo.gnuyog.goldstarmall.domain.Member;
import kr.ac.kopo.gnuyog.goldstarmall.domain.Order;
import kr.ac.kopo.gnuyog.goldstarmall.domain.PaymentMethod;
import kr.ac.kopo.gnuyog.goldstarmall.domain.PaymentType;
import kr.ac.kopo.gnuyog.goldstarmall.exception.BusinessException;
import kr.ac.kopo.gnuyog.goldstarmall.exception.NotFoundException;
import kr.ac.kopo.gnuyog.goldstarmall.exception.PaymentDeclinedException;
import kr.ac.kopo.gnuyog.goldstarmall.repository.MemberRepository;
import kr.ac.kopo.gnuyog.goldstarmall.repository.PaymentMethodRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

// 결제 수단 서비스 : 신용카드 / 체크카드 / 하이브리드카드 / 계좌 등록, 삭제, 조회, 결제(승인 / 거절), 환불
// 실제 카드사 / 은행과 연결하지 않는다. 등록할 때 입력한 한도 / 잔액으로 결제를 승인하거나 거절한다
// 번호는 형식만 검사하고 끝 4자리만 저장한다
// 카드는 CVC(3자리)와 카드 비밀번호 앞 2자리도 받지만, 형식만 검사하고 저장하지 않는다
@Service
@Transactional
public class PaymentMethodService {

    // 한 회원이 등록할 수 있는 결제 수단 개수
    public static final int MAX_COUNT = 5;

    // 카드번호 자리 수 (국내 신용 / 체크카드는 16자리)
    private static final int CARD_NUMBER_LENGTH = 16;

    // 계좌번호 자리 수 (은행마다 달라서 범위로 검사한다)
    private static final int ACCOUNT_NUMBER_MIN_LENGTH = 10;
    private static final int ACCOUNT_NUMBER_MAX_LENGTH = 14;

    // CVC 자리 수 (카드 뒷면 서명란의 숫자), 카드 비밀번호 앞자리 수
    private static final int CVC_LENGTH = 3;
    private static final int CARD_PASSWORD_LENGTH = 2;

    // 신용카드 한도 범위 (등록할 때 입력)
    public static final int CREDIT_LIMIT_MIN = 10_000;
    public static final int CREDIT_LIMIT_MAX = 50_000_000;

    // 잔액 범위 (체크카드, 하이브리드카드, 계좌를 등록할 때 입력)
    public static final int BALANCE_MAX = 100_000_000;

    private final PaymentMethodRepository paymentMethodRepository;
    private final MemberRepository memberRepository;

    // 결제할 때 결제 수단을 잠근다 (같은 카드로 동시에 두 번 결제해도 한도 / 잔액보다 많이 빠지지 않게)
    private final EntityManager entityManager;

    public PaymentMethodService(PaymentMethodRepository paymentMethodRepository, MemberRepository memberRepository,
                                EntityManager entityManager) {
        this.paymentMethodRepository = paymentMethodRepository;
        this.memberRepository = memberRepository;
        this.entityManager = entityManager;
    }

    // 내 결제 수단 목록 (등록한 순서대로)
    @Transactional(readOnly = true)
    public List<PaymentMethod> findMyPaymentMethods(Long memberId) {
        return paymentMethodRepository.findByMemberOrderByIdAsc(getMember(memberId));
    }

    // 결제 수단 등록
    // type : CREDIT_CARD / DEBIT_CARD / HYBRID_CARD / BANK_ACCOUNT, company : 카드사 또는 은행
    // number : 카드번호 / 계좌번호 (하이픈, 공백 허용)
    // cvc, cardPassword : 카드일 때만 검사한다 (계좌면 쓰지 않는다). 둘 다 저장하지 않는다
    // amount : 신용카드는 한도, 체크카드 / 하이브리드카드 / 계좌는 잔액 (쉼표 허용)
    public PaymentMethod register(Long memberId, String type, String company, String number,
                                  String cvc, String cardPassword, String amount) {
        Member member = getMember(memberId);
        if (member.isAdmin()) {
            throw new BusinessException("관리자는 결제 수단을 등록하지 않습니다.");
        }

        // 1) 종류
        PaymentType paymentType = parseType(type);

        // 2) 카드사 / 은행 : 종류에 맞는 목록에서 골라야 한다 (신용카드에 은행을 고르면 안 된다)
        if (company == null || !paymentType.getCompanies().contains(company)) {
            if (paymentType.isCard()) {
                throw new BusinessException("카드사를 선택해 주세요.");
            }
            throw new BusinessException("은행을 선택해 주세요.");
        }

        // 3) 번호 : 숫자만 남기고 자리 수 검사
        String digits = number == null ? "" : number.replaceAll("[\\s-]", "");
        if (digits.isEmpty()) {
            throw new BusinessException(paymentType.getNumberName() + "를 입력해 주세요.");
        }
        if (!digits.matches("[0-9]+")) {
            throw new BusinessException(paymentType.getNumberName() + "는 숫자만 입력해 주세요.");
        }
        if (paymentType.isCard() && digits.length() != CARD_NUMBER_LENGTH) {
            throw new BusinessException("카드번호는 " + CARD_NUMBER_LENGTH + "자리입니다.");
        }
        if (!paymentType.isCard()
                && (digits.length() < ACCOUNT_NUMBER_MIN_LENGTH || digits.length() > ACCOUNT_NUMBER_MAX_LENGTH)) {
            throw new BusinessException("계좌번호는 " + ACCOUNT_NUMBER_MIN_LENGTH + " ~ "
                    + ACCOUNT_NUMBER_MAX_LENGTH + "자리입니다.");
        }
        String lastDigits = digits.substring(digits.length() - 4);

        // 4) 카드 : CVC 3자리, 카드 비밀번호 앞 2자리 (형식만 검사하고 저장하지 않는다)
        if (paymentType.isCard()) {
            if (cvc == null || !cvc.trim().matches("[0-9]{" + CVC_LENGTH + "}")) {
                throw new BusinessException("CVC는 숫자 " + CVC_LENGTH + "자리입니다.");
            }
            if (cardPassword == null || !cardPassword.trim().matches("[0-9]{" + CARD_PASSWORD_LENGTH + "}")) {
                throw new BusinessException("카드 비밀번호 앞 " + CARD_PASSWORD_LENGTH + "자리를 숫자로 입력해 주세요.");
            }
        }

        // 5) 한도 / 잔액
        int money = parseAmount(amount, paymentType);

        // 6) 개수, 중복
        if (paymentMethodRepository.countByMember(member) >= MAX_COUNT) {
            throw new BusinessException("결제 수단은 " + MAX_COUNT + "개까지 등록할 수 있습니다.");
        }
        if (paymentMethodRepository.existsByMemberAndTypeAndCompanyAndLastDigits(member, paymentType, company, lastDigits)) {
            throw new BusinessException("이미 등록된 결제 수단입니다.");
        }

        // 7) 저장 (번호 전체, CVC, 카드 비밀번호는 버리고 끝 4자리만 저장한다)
        PaymentMethod paymentMethod = new PaymentMethod();
        paymentMethod.setMember(member);
        paymentMethod.setType(paymentType);
        paymentMethod.setCompany(company);
        paymentMethod.setLastDigits(lastDigits);
        if (paymentType == PaymentType.CREDIT_CARD) {
            paymentMethod.setCreditLimit(money);
        } else {
            paymentMethod.setBalance(money);
        }
        if (paymentType == PaymentType.HYBRID_CARD) {
            paymentMethod.setCreditLimit(PaymentType.HYBRID_CREDIT_LIMIT);
        }
        paymentMethod.setCreditUsed(0);
        paymentMethod.setCreatedAt(LocalDateTime.now());
        return paymentMethodRepository.save(paymentMethod);
    }

    // 결제 수단 삭제 : 본인 것만. 이미 한 주문에는 결제 수단 이름이 따로 저장되어 있어서 지워도 주문 내역은 그대로다
    public void delete(Long memberId, Long paymentMethodId) {
        paymentMethodRepository.delete(findMine(memberId, paymentMethodId));
    }

    // 주문할 때 고른 결제 수단 확인 : 고르지 않았거나 본인 것이 아니면 주문할 수 없다
    @Transactional(readOnly = true)
    public PaymentMethod findMine(Long memberId, Long paymentMethodId) {
        if (paymentMethodId == null) {
            throw new BusinessException("결제 수단을 선택해 주세요.");
        }
        PaymentMethod paymentMethod = paymentMethodRepository.findById(paymentMethodId).orElse(null);
        if (paymentMethod == null || !paymentMethod.getMember().getId().equals(memberId)) {
            throw new NotFoundException("결제 수단을 찾을 수 없습니다.");
        }
        return paymentMethod;
    }

    // ===== 결제 / 환불 =====

    // 결제 : 한도 / 잔액이 충분하면 빼고, 모자라면 PaymentDeclinedException 으로 거절한다
    // 신용으로 낸 금액을 돌려준다 (주문에 기록해 두었다가 환불할 때 쓴다)
    //  - 신용카드     : 남은 한도 안에서 전액 신용
    //  - 체크카드, 계좌 : 잔액 안에서 전액 잔액
    //  - 하이브리드카드 : 잔액을 먼저 쓰고, 모자란 만큼 신용 (잔액 + 남은 신용 한도를 넘으면 거절)
    // 주문 서비스의 트랜잭션 안에서 불리므로, 거절되면 그 주문에서 줄인 재고도 함께 원래대로 돌아간다
    public int charge(PaymentMethod paymentMethod, int amount) {
        // 잠그고 최신 한도 / 잔액을 다시 읽는다 (같은 수단으로 동시에 결제하면 뒤 결제는 여기서 기다린다)
        entityManager.refresh(paymentMethod, LockModeType.PESSIMISTIC_WRITE);

        PaymentType type = paymentMethod.getType();
        if (amount > paymentMethod.getAvailableAmount()) {
            throw new PaymentDeclinedException(declineMessage(paymentMethod, amount));
        }

        // 잔액에서 낼 금액, 신용으로 낼 금액
        int fromBalance = 0;
        if (type.isUsesBalance()) {
            fromBalance = Math.min(amount, paymentMethod.getBalance());
        }
        int fromCredit = amount - fromBalance;

        paymentMethod.setBalance(paymentMethod.getBalance() - fromBalance);
        paymentMethod.setCreditUsed(paymentMethod.getCreditUsed() + fromCredit);
        return fromCredit;
    }

    // 환불 : 주문에 기록해 둔 대로 잔액 / 신용 한도를 되돌린다 (주문취소, 주문거절, 반품승인)
    // 결제 수단을 이미 지웠거나, 이 기능이 생기기 전의 주문이면 되돌릴 곳이 없으므로 아무것도 하지 않는다
    public void refund(Order order) {
        if (order.getPaymentMethodId() == null) {
            return;
        }
        PaymentMethod paymentMethod = paymentMethodRepository.findById(order.getPaymentMethodId()).orElse(null);
        if (paymentMethod == null) {
            return;
        }
        entityManager.refresh(paymentMethod, LockModeType.PESSIMISTIC_WRITE);

        paymentMethod.setCreditUsed(Math.max(0, paymentMethod.getCreditUsed() - order.getPaidByCredit()));
        if (paymentMethod.getType().isUsesBalance()) {
            paymentMethod.setBalance(paymentMethod.getBalance() + order.getPaidByBalance());
        }
    }

    // 거절 문구 : 왜 거절되었는지, 얼마까지 결제할 수 있는지
    private String declineMessage(PaymentMethod paymentMethod, int amount) {
        String price = " (결제 금액 " + won(amount);
        switch (paymentMethod.getType()) {
            case CREDIT_CARD:
                return "신용카드 한도를 초과해 결제가 거절되었습니다." + price
                        + ", 남은 한도 " + won(paymentMethod.getRemainingCredit()) + ")";
            case HYBRID_CARD:
                return "하이브리드카드 결제 가능 금액을 초과해 결제가 거절되었습니다." + price
                        + ", 잔액 " + won(paymentMethod.getBalance())
                        + " + 남은 신용 한도 " + won(paymentMethod.getRemainingCredit()) + ")";
            default:
                return "잔액이 부족해 결제가 거절되었습니다." + price
                        + ", 잔액 " + won(paymentMethod.getBalance()) + ")";
        }
    }

    // ===== 도우미 =====

    // 한도 / 잔액 문자열 → 숫자 (쉼표, 공백, "원" 허용)
    // 신용카드는 한도 1만 ~ 5천만원, 나머지는 잔액 0 ~ 1억원
    private int parseAmount(String amount, PaymentType type) {
        // 조사까지 붙여 둔다 (한도를 / 잔액을, 한도는 / 잔액은)
        boolean credit = type == PaymentType.CREDIT_CARD;
        String object = credit ? "한도를" : "잔액을";
        String subject = credit ? "한도는" : "잔액은";
        String digits = amount == null ? "" : amount.replaceAll("[\\s,원]", "");
        if (digits.isEmpty()) {
            throw new BusinessException(object + " 입력해 주세요.");
        }
        if (!digits.matches("[0-9]{1,10}")) {
            throw new BusinessException(subject + " 숫자로 입력해 주세요.");
        }
        long value = Long.parseLong(digits);
        if (credit && (value < CREDIT_LIMIT_MIN || value > CREDIT_LIMIT_MAX)) {
            throw new BusinessException("한도는 " + won(CREDIT_LIMIT_MIN) + " ~ " + won(CREDIT_LIMIT_MAX) + "입니다.");
        }
        if (!credit && value > BALANCE_MAX) {
            throw new BusinessException("잔액은 " + won(BALANCE_MAX) + "까지 입력할 수 있습니다.");
        }
        return (int) value;
    }

    // 금액 → "12,345원"
    private String won(int amount) {
        return String.format("%,d원", amount);
    }

    // 종류 문자열 → PaymentType (없는 값이면 오류)
    private PaymentType parseType(String type) {
        if (type == null || type.isBlank()) {
            throw new BusinessException("결제 수단 종류를 선택해 주세요.");
        }
        try {
            return PaymentType.valueOf(type.trim());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("결제 수단 종류를 선택해 주세요.");
        }
    }

    private Member getMember(Long memberId) {
        Member member = memberRepository.findById(memberId).orElse(null);
        if (member == null) {
            throw new NotFoundException("회원을 찾을 수 없습니다.");
        }
        return member;
    }
}
