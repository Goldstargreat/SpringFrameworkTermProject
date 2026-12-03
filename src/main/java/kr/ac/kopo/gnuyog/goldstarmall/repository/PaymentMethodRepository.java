package kr.ac.kopo.gnuyog.goldstarmall.repository;

import kr.ac.kopo.gnuyog.goldstarmall.domain.Member;
import kr.ac.kopo.gnuyog.goldstarmall.domain.PaymentMethod;
import kr.ac.kopo.gnuyog.goldstarmall.domain.PaymentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

// 결제 수단 리포지토리
public interface PaymentMethodRepository extends JpaRepository<PaymentMethod, Long> {

    // 한 회원의 결제 수단 (등록한 순서대로)
    List<PaymentMethod> findByMemberOrderByIdAsc(Member member);

    // 같은 결제 수단이 이미 등록되어 있는지 (종류, 카드사/은행, 끝 4자리가 모두 같으면 같은 수단으로 본다)
    boolean existsByMemberAndTypeAndCompanyAndLastDigits(Member member, PaymentType type, String company, String lastDigits);

    // 한 회원의 결제 수단 개수
    long countByMember(Member member);
}
