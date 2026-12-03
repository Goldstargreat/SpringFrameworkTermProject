package kr.ac.kopo.gnuyog.goldstarmall.exception;

// 결제가 거절되었을 때 던지는 예외 (신용카드 한도 초과, 체크카드 / 계좌 잔액 부족, 하이브리드카드 결제 가능 금액 초과)
// BusinessException 을 상속한다. 바로 주문은 이 예외일 때 상품 화면 대신 주문서로 돌아가 다른 결제 수단을 고르게 한다
public class PaymentDeclinedException extends BusinessException {

    public PaymentDeclinedException(String message) {
        super(message);
    }
}
