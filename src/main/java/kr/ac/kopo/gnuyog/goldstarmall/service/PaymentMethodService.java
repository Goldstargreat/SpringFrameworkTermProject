package kr.ac.kopo.gnuyog.goldstarmall.service;

import kr.ac.kopo.gnuyog.goldstarmall.domain.Member;
import kr.ac.kopo.gnuyog.goldstarmall.domain.PaymentMethod;
import kr.ac.kopo.gnuyog.goldstarmall.domain.PaymentType;
import kr.ac.kopo.gnuyog.goldstarmall.exception.BusinessException;
import kr.ac.kopo.gnuyog.goldstarmall.exception.NotFoundException;
import kr.ac.kopo.gnuyog.goldstarmall.repository.MemberRepository;
import kr.ac.kopo.gnuyog.goldstarmall.repository.PaymentMethodRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

// 결제 수단 서비스 : 신용카드 / 직불카드 / 계좌 등록, 삭제, 조회, 주문할 때 고른 수단 확인
// 실제 결제는 하지 않는다. 번호는 형식만 검사하고 끝 4자리만 저장한다
// 카드는 CVC(3자리)와 카드 비밀번호 앞 2자리도 받지만, 형식만 검사하고 저장하지 않는다
@Service
@Transactional
public class PaymentMethodService {

    // 한 회원이 등록할 수 있는 결제 수단 개수
    public static final int MAX_COUNT = 5;

    // 카드번호 자리 수 (국내 신용 / 직불카드는 16자리)
    private static final int CARD_NUMBER_LENGTH = 16;

    // 계좌번호 자리 수 (은행마다 달라서 범위로 검사한다)
    private static final int ACCOUNT_NUMBER_MIN_LENGTH = 10;
    private static final int ACCOUNT_NUMBER_MAX_LENGTH = 14;

    // CVC 자리 수 (카드 뒷면 서명란의 숫자), 카드 비밀번호 앞자리 수
    private static final int CVC_LENGTH = 3;
    private static final int CARD_PASSWORD_LENGTH = 2;

    private final PaymentMethodRepository paymentMethodRepository;
    private final MemberRepository memberRepository;

    public PaymentMethodService(PaymentMethodRepository paymentMethodRepository, MemberRepository memberRepository) {
        this.paymentMethodRepository = paymentMethodRepository;
        this.memberRepository = memberRepository;
    }

    // 내 결제 수단 목록 (등록한 순서대로)
    @Transactional(readOnly = true)
    public List<PaymentMethod> findMyPaymentMethods(Long memberId) {
        return paymentMethodRepository.findByMemberOrderByIdAsc(getMember(memberId));
    }

    // 결제 수단 등록
    // type : CREDIT_CARD / DEBIT_CARD / BANK_ACCOUNT, company : 카드사 또는 은행, number : 카드번호 / 계좌번호 (하이픈, 공백 허용)
    // cvc, cardPassword : 카드일 때만 검사한다 (계좌면 쓰지 않는다). 둘 다 저장하지 않는다
    public PaymentMethod register(Long memberId, String type, String company, String number,
                                  String cvc, String cardPassword) {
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

        // 5) 개수, 중복
        if (paymentMethodRepository.countByMember(member) >= MAX_COUNT) {
            throw new BusinessException("결제 수단은 " + MAX_COUNT + "개까지 등록할 수 있습니다.");
        }
        if (paymentMethodRepository.existsByMemberAndTypeAndCompanyAndLastDigits(member, paymentType, company, lastDigits)) {
            throw new BusinessException("이미 등록된 결제 수단입니다.");
        }

        // 6) 저장 (번호 전체, CVC, 카드 비밀번호는 버리고 끝 4자리만 저장한다)
        PaymentMethod paymentMethod = new PaymentMethod();
        paymentMethod.setMember(member);
        paymentMethod.setType(paymentType);
        paymentMethod.setCompany(company);
        paymentMethod.setLastDigits(lastDigits);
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

    // ===== 도우미 =====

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
