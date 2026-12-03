package kr.ac.kopo.gnuyog.goldstarmall.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

// 주문 엔티티
// ORDER 는 SQL 예약어(ORDER BY)라서 테이블 이름을 orders 로 지정한다
@Entity
@Table(name = "orders")
public class Order {

    // 반품 신청 기간 (배송완료 후 며칠까지)
    public static final int RETURN_PERIOD_DAYS = 14;

    // 기본 주문번호의 날짜 부분 형식  예) 2026-11-24 → 20261124
    private static final DateTimeFormatter ORDER_NUMBER_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    // ===== 기본 정보 =====

    // 주문 id : DB가 자동으로 붙이는 기본키. 주문 상품(order_items)이 이 값으로 주문을 가리키므로 바꾸지 않는다
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 주문번호 : 화면에 보여 주는 번호 (예: 20261124-0012). 주문할 때 자동으로 붙고, 관리자가 고칠 수 있다
    // 기본키(id)와 따로 두었기 때문에 바꿔도 주문 상품과의 연결은 그대로다. 중복은 안 된다
    @Column(unique = true, length = 30)
    private String orderNumber;

    // 회원 1명 : 주문 N건
    @ManyToOne
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    // 주문 1건 : 주문 상품 N개
    // mappedBy = "order" : 외래키는 OrderItem.order 쪽에 있다는 뜻
    // cascade = ALL : 주문을 저장하면 주문 상품들도 함께 저장된다
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    private List<OrderItem> orderItems = new ArrayList<>();

    // 주문 일시
    private LocalDateTime orderedAt;

    // 배송 상태. EnumType.STRING : DB에 "SHIPPED" 같은 글자로 저장된다
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShippingStatus status;

    // ===== 받는 사람 =====

    // 받는 사람 이름
    @Column(nullable = false, length = 30)
    private String receiverName;

    // 받는 사람 연락처
    @Column(nullable = false, length = 20)
    private String receiverPhone;

    // 배송지 주소 (회원의 기본 주소와 따로, 주문마다 저장한다) → shipping_address 컬럼
    @Column(nullable = false, length = 200)
    private String shippingAddress;

    // ===== 결제 수단 =====

    // 결제 수단 : 주문할 때 고른 수단의 이름을 그대로 저장한다 (예: 신한카드 신용카드 ****1234)
    // 결제 수단(PaymentMethod)을 가리키지 않고 이름을 복사해 두므로, 나중에 그 수단을 지워도 주문에는 그대로 남는다
    // 실제 결제 기능은 없다. 이 기능이 생기기 전의 주문은 비어 있을(null) 수 있다
    @Column(length = 60)
    private String paymentMethod;

    // 결제한 수단의 번호 (payment_methods.id) : 환불할 때 그 수단의 잔액 / 한도를 되돌리기 위해 기억한다
    // 외래키로 묶지 않아서 회원이 그 수단을 지워도 주문은 그대로 남는다 (지운 수단에는 되돌리지 않는다)
    private Long paymentMethodId;

    // 결제 금액 중 신용으로 낸 금액 : 신용카드는 전액, 직불카드 / 계좌는 0, 하이브리드카드는 잔액이 모자라 신용으로 넘어간 만큼
    // 나머지(결제 금액 - 신용 금액)는 잔액에서 빠졌다. 환불할 때 이 비율대로 되돌린다
    private Integer paidByCredit;

    // ===== 금액 =====

    // 총 결제 금액 : 등급 할인을 뺀, 손님이 실제로 낸 금액 (환불도 이 금액으로 한다)
    @Column(nullable = false)
    private int totalPrice;

    // 등급 할인 금액 : 주문할 때의 등급 할인율로 계산해 저장한다 (나중에 등급이 바뀌어도 그대로)
    // 이 기능이 생기기 전의 주문은 비어 있을(null) 수 있어서, getDiscountAmount() 에서 0 으로 본다
    private Integer discountAmount;

    // 주문할 때의 회원 등급 (할인 내역에 "골드 5%" 처럼 보여 주기 위해)
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private MemberGrade orderGrade;

    // ===== 환불 / 거절 =====

    // 환불 금액 : 주문취소/주문거절/반품완료 때 결제 금액 전체를 돌려준다 (환불 전에는 null)
    // 실제 결제(카드, 계좌) 기능이 없으므로 "얼마를 언제 환불했는지"를 기록해 화면에 보여 준다
    private Integer refundAmount;

    // 환불 일시
    private LocalDateTime refundedAt;

    // 거절 사유 : 관리자가 주문을 거절할 때 남긴다 (손님에게 보여 준다)
    @Column(length = 200)
    private String rejectReason;

    // ===== 배송완료 / 반품 =====

    // 배송완료 일시 : 반품 신청 기한(배송완료 후 14일)을 계산하는 데 쓴다
    // 이 기능이 생기기 전에 배송완료된 주문은 비어 있을(null) 수 있어서, 그때는 주문 일시로 계산한다
    private LocalDateTime deliveredAt;

    // 반품 사유 : 손님이 반품을 신청할 때 남긴다
    @Column(length = 200)
    private String returnReason;

    // 반품 신청 일시
    private LocalDateTime returnRequestedAt;

    // 반품 거절 사유 : 관리자가 검수 후 반품을 거절할 때 남긴다 (손님에게 보여 준다, 거절된 주문은 다시 신청할 수 없다)
    @Column(length = 200)
    private String returnRejectReason;

    // ===== 회원 화면에서 숨김 =====

    // 회원이 내 주문내역에서 삭제했는지 : 실제로 지우지 않고 회원 화면에서만 숨긴다
    // (지워 버리면 누적 구매액/등급, 상품평 작성 자격이 사라지고, 관리자도 주문을 볼 수 없게 된다)
    // 이 기능이 생기기 전의 주문은 비어 있을(null) 수 있어서, isHiddenByMember() 에서 false 로 본다
    private Boolean hiddenByMember;

    public Order() {
    }

    // ===== 주문 상품 =====

    // 주문에 주문 상품을 추가하면서, 주문 상품 쪽에도 "내 주문은 이것"이라고 알려 준다 (양방향 연결)
    public void addOrderItem(OrderItem orderItem) {
        orderItems.add(orderItem);
        orderItem.setOrder(this);
    }

    // ===== 주문번호 =====

    // 자동으로 붙이는 기본 주문번호 : 주문 날짜 + "-" + id 4자리 (예: 2026-11-24 의 12번 주문 → 20261124-0012)
    // 주문 일시가 없으면 날짜 자리를 00000000 으로 채운다
    public String makeDefaultOrderNumber() {
        String date = "00000000";
        if (orderedAt != null) {
            date = orderedAt.format(ORDER_NUMBER_DATE_FORMAT);
        }
        return date + "-" + String.format("%04d", id);
    }

    // 화면에 보여 줄 주문번호 (화면에서 order.displayNumber 로 사용)
    // SQL 로 직접 넣은 주문처럼 아직 주문번호가 없으면 기본 주문번호를 보여 준다
    public String getDisplayNumber() {
        if (orderNumber != null) {
            return orderNumber;
        }
        return makeDefaultOrderNumber();
    }

    // ===== 금액 =====

    // 상품 금액 합계 (할인 전) = 결제 금액 + 할인 금액. 화면에서 order.originalPrice 로 사용
    public int getOriginalPrice() {
        return totalPrice + getDiscountAmount();
    }

    // 등급 할인 금액 (기록이 없는 옛 주문은 0원)
    public int getDiscountAmount() {
        if (discountAmount == null) {
            return 0;
        }
        return discountAmount;
    }

    // 환불이 끝난 주문인지 (화면에서 order.refunded 로 사용)
    public boolean isRefunded() {
        return refundedAt != null;
    }

    // ===== 반품 =====

    // 반품 신청 마감 일시 = 배송완료 일시 + 14일 (화면에서 order.returnDeadline 으로 사용)
    // 배송완료 일시가 없는 옛 주문은 주문 일시로 계산하고, 둘 다 없으면 null
    public LocalDateTime getReturnDeadline() {
        LocalDateTime base = deliveredAt;
        if (base == null) {
            base = orderedAt;
        }
        if (base == null) {
            return null;
        }
        return base.plusDays(RETURN_PERIOD_DAYS);
    }

    // 지금 반품을 신청할 수 있는지 : 배송완료 상태 + 14일 이내 + 반품을 거절당한 적이 없음
    // 화면에서 order.returnable 로 사용
    public boolean isReturnable() {
        if (status != ShippingStatus.DELIVERED) {
            return false;
        }
        if (returnRejectReason != null) {
            return false;
        }
        LocalDateTime deadline = getReturnDeadline();
        if (deadline == null) {
            return false;
        }
        boolean pastDeadline = LocalDateTime.now().isAfter(deadline);
        return !pastDeadline;
    }

    // ===== getter / setter (필드 순서대로) =====

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public void setOrderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
    }

    public Member getMember() {
        return member;
    }

    public void setMember(Member member) {
        this.member = member;
    }

    public List<OrderItem> getOrderItems() {
        return orderItems;
    }

    public void setOrderItems(List<OrderItem> orderItems) {
        this.orderItems = orderItems;
    }

    public LocalDateTime getOrderedAt() {
        return orderedAt;
    }

    public void setOrderedAt(LocalDateTime orderedAt) {
        this.orderedAt = orderedAt;
    }

    public ShippingStatus getStatus() {
        return status;
    }

    public void setStatus(ShippingStatus status) {
        this.status = status;
    }

    public String getReceiverName() {
        return receiverName;
    }

    public void setReceiverName(String receiverName) {
        this.receiverName = receiverName;
    }

    public String getReceiverPhone() {
        return receiverPhone;
    }

    public void setReceiverPhone(String receiverPhone) {
        this.receiverPhone = receiverPhone;
    }

    public String getShippingAddress() {
        return shippingAddress;
    }

    public void setShippingAddress(String shippingAddress) {
        this.shippingAddress = shippingAddress;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public Long getPaymentMethodId() {
        return paymentMethodId;
    }

    public void setPaymentMethodId(Long paymentMethodId) {
        this.paymentMethodId = paymentMethodId;
    }

    // 신용으로 낸 금액 (이 기능이 생기기 전의 주문은 0)
    public int getPaidByCredit() {
        return paidByCredit == null ? 0 : paidByCredit;
    }

    public void setPaidByCredit(Integer paidByCredit) {
        this.paidByCredit = paidByCredit;
    }

    // 잔액에서 낸 금액 = 결제 금액 - 신용으로 낸 금액
    public int getPaidByBalance() {
        return totalPrice - getPaidByCredit();
    }

    // 잔액과 신용으로 나눠 냈는지 (하이브리드카드로 잔액이 모자랐던 주문) : 주문 상세에 나눠서 보여 준다
    public boolean isSplitPayment() {
        return getPaidByCredit() > 0 && getPaidByCredit() < totalPrice;
    }

    public int getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(int totalPrice) {
        this.totalPrice = totalPrice;
    }

    // getDiscountAmount() 는 위 '금액' 에 있다
    public void setDiscountAmount(int discountAmount) {
        this.discountAmount = discountAmount;
    }

    public MemberGrade getOrderGrade() {
        return orderGrade;
    }

    public void setOrderGrade(MemberGrade orderGrade) {
        this.orderGrade = orderGrade;
    }

    public Integer getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(Integer refundAmount) {
        this.refundAmount = refundAmount;
    }

    public LocalDateTime getRefundedAt() {
        return refundedAt;
    }

    public void setRefundedAt(LocalDateTime refundedAt) {
        this.refundedAt = refundedAt;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public void setRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
    }

    public LocalDateTime getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(LocalDateTime deliveredAt) {
        this.deliveredAt = deliveredAt;
    }

    public String getReturnReason() {
        return returnReason;
    }

    public void setReturnReason(String returnReason) {
        this.returnReason = returnReason;
    }

    public LocalDateTime getReturnRequestedAt() {
        return returnRequestedAt;
    }

    public void setReturnRequestedAt(LocalDateTime returnRequestedAt) {
        this.returnRequestedAt = returnRequestedAt;
    }

    public String getReturnRejectReason() {
        return returnRejectReason;
    }

    public void setReturnRejectReason(String returnRejectReason) {
        this.returnRejectReason = returnRejectReason;
    }

    public boolean isHiddenByMember() {
        return Boolean.TRUE.equals(hiddenByMember);
    }

    public void setHiddenByMember(boolean hiddenByMember) {
        this.hiddenByMember = hiddenByMember;
    }
}
