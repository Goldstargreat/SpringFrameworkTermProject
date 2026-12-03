package kr.ac.kopo.gnuyog.goldstarmall.controller;

import jakarta.servlet.http.HttpSession;
import kr.ac.kopo.gnuyog.goldstarmall.config.SessionConst;
import kr.ac.kopo.gnuyog.goldstarmall.domain.Member;
import kr.ac.kopo.gnuyog.goldstarmall.domain.Order;
import kr.ac.kopo.gnuyog.goldstarmall.domain.Product;
import kr.ac.kopo.gnuyog.goldstarmall.domain.ProductOption;
import kr.ac.kopo.gnuyog.goldstarmall.exception.BusinessException;
import kr.ac.kopo.gnuyog.goldstarmall.exception.PaymentDeclinedException;
import kr.ac.kopo.gnuyog.goldstarmall.service.MemberService;
import kr.ac.kopo.gnuyog.goldstarmall.service.OrderService;
import kr.ac.kopo.gnuyog.goldstarmall.service.PaymentMethodService;
import kr.ac.kopo.gnuyog.goldstarmall.service.ProductService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

// 주문 컨트롤러 : 장바구니 주문, 바로 주문, 내 주문 목록/상세, 주문 취소, 반품 신청, 주문내역 삭제
// 로그인한 사람만 들어올 수 있다 (로그인한 회원 번호는 세션에 들어 있다)
@Controller
@RequestMapping("/orders")
public class OrderController {

    // 배송 진행 막대에 표시할 단계 이름 (순서대로 1~5단계)
    private static final List<String> SHIPPING_STEPS = List.of("주문접수", "입고", "출고", "배송중", "배송완료");

    // 받는 사람 정보가 비어 있을 때의 메시지
    private static final String RECEIVER_REQUIRED = "받는 사람, 연락처, 배송지를 모두 입력해 주세요.";

    // 결제 수단을 고르지 않았을 때의 메시지
    private static final String PAYMENT_REQUIRED = "결제 수단을 선택해 주세요.";

    private final OrderService orderService;
    private final ProductService productService;
    private final MemberService memberService;
    private final PaymentMethodService paymentMethodService;

    public OrderController(OrderService orderService, ProductService productService, MemberService memberService,
                           PaymentMethodService paymentMethodService) {
        this.orderService = orderService;
        this.productService = productService;
        this.memberService = memberService;
        this.paymentMethodService = paymentMethodService;
    }

    // ===== 장바구니 주문 =====

    // 주문하기 : 장바구니 화면의 주문서에서 넘어온다
    @PostMapping
    public String create(@RequestParam(name = "paymentMethodId", required = false) Long paymentMethodId,
                         @RequestParam("receiverName") String receiverName,
                         @RequestParam("receiverPhone") String receiverPhone,
                         @RequestParam("shippingAddress") String shippingAddress,
                         HttpSession session,
                         RedirectAttributes redirectAttributes) {
        // 받는 사람 정보가 비어 있으면 주문할 수 없다
        if (isBlank(receiverName, receiverPhone, shippingAddress)) {
            redirectAttributes.addFlashAttribute("error", RECEIVER_REQUIRED);
            return "redirect:/cart";
        }
        // 결제 수단을 고르지 않았으면 주문할 수 없다
        if (paymentMethodId == null) {
            redirectAttributes.addFlashAttribute("error", PAYMENT_REQUIRED);
            return "redirect:/cart";
        }

        try {
            Order order = orderService.createOrder(loginMemberId(session), paymentMethodId,
                    receiverName.trim(), receiverPhone.trim(), shippingAddress.trim());
            redirectAttributes.addFlashAttribute("message", "주문이 완료되었습니다.");
            return "redirect:/orders/" + order.getId();
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/cart";
        }
    }

    // ===== 바로 주문하기 (상품 상세 화면 → 주문서 → 주문 완료) =====

    // 바로 주문 주문서 화면 : 상품 상세 화면의 "바로 주문하기" 버튼으로 들어온다
    // 예) /orders/direct?productId=2&quantity=3  (옵션 상품이면 &optionId=5 도 붙는다)
    @GetMapping("/direct")
    public String directForm(@RequestParam(name = "productId", required = false) Long productId,
                             @RequestParam(name = "optionId", required = false) Long optionId,
                             @RequestParam(name = "quantity", required = false) String quantity,
                             HttpSession session,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        // 1) 상품 확인
        Product product = null;
        if (productId != null) {
            product = productService.findById(productId);
        }
        if (product == null) {
            redirectAttributes.addFlashAttribute("error", "상품을 찾을 수 없습니다.");
            return "redirect:/";
        }

        // 2) 옵션, 수량 확인 (문제가 있으면 상품 화면으로 돌아간다)
        int count = parseQuantity(quantity);
        ProductOption option;
        try {
            option = productService.resolveOption(product, optionId);
            orderService.checkDirectOrderQuantity(product, option, count);
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/products/" + productId;
        }

        // 3) 주문서에 보여 줄 값
        Member member = memberService.findById(loginMemberId(session));
        model.addAttribute("product", product);
        model.addAttribute("option", option);
        model.addAttribute("quantity", count);
        // 등급 할인 : 상품 금액, 할인 금액, 결제 금액 (실제 계산은 주문할 때 OrderService 가 한다)
        int originalPrice = product.getSalePrice() * count;  // 오늘의 할인이 적용된 판매 가격 기준
        int discount = member.getGrade().discountOf(originalPrice);
        model.addAttribute("originalPrice", originalPrice);
        model.addAttribute("discount", discount);
        model.addAttribute("totalPrice", originalPrice - discount);
        // 받는 사람 정보를 회원 정보로 미리 채우기 위해
        model.addAttribute("member", member);
        // 결제 수단 : 마이페이지에서 등록해 둔 것 중에 고른다
        model.addAttribute("paymentMethods", paymentMethodService.findMyPaymentMethods(member.getId()));
        return "order/direct";
    }

    // 바로 주문 처리
    @PostMapping("/direct")
    public String createDirect(@RequestParam("productId") Long productId,
                               @RequestParam(name = "optionId", required = false) Long optionId,
                               @RequestParam("quantity") String quantity,
                               @RequestParam(name = "paymentMethodId", required = false) Long paymentMethodId,
                               @RequestParam("receiverName") String receiverName,
                               @RequestParam("receiverPhone") String receiverPhone,
                               @RequestParam("shippingAddress") String shippingAddress,
                               HttpSession session,
                               RedirectAttributes redirectAttributes) {
        int count = parseQuantity(quantity);

        // 받는 사람 정보가 비어 있으면 같은 주문서로 돌아간다
        if (isBlank(receiverName, receiverPhone, shippingAddress)) {
            redirectAttributes.addFlashAttribute("error", RECEIVER_REQUIRED);
            return "redirect:" + directFormLink(productId, optionId, count);
        }
        // 결제 수단을 고르지 않았으면 같은 주문서로 돌아간다
        if (paymentMethodId == null) {
            redirectAttributes.addFlashAttribute("error", PAYMENT_REQUIRED);
            return "redirect:" + directFormLink(productId, optionId, count);
        }

        try {
            Order order = orderService.createDirectOrder(loginMemberId(session), productId, optionId, count,
                    paymentMethodId,
                    receiverName.trim(), receiverPhone.trim(), shippingAddress.trim());
            redirectAttributes.addFlashAttribute("message", "주문이 완료되었습니다.");
            return "redirect:/orders/" + order.getId();
        } catch (PaymentDeclinedException e) {
            // 결제 거절(한도 초과, 잔액 부족) : 같은 주문서로 돌아가 다른 결제 수단을 고르게 한다
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:" + directFormLink(productId, optionId, count);
        } catch (BusinessException e) {
            // 재고 부족 등 : 상품 화면으로 돌아가 남은 재고를 다시 보게 한다
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/products/" + productId;
        }
    }

    // 바로 주문 주문서 주소  예) /orders/direct?productId=2&quantity=3&optionId=5
    private String directFormLink(Long productId, Long optionId, int count) {
        String link = "/orders/direct?productId=" + productId + "&quantity=" + count;
        if (optionId != null) {
            link = link + "&optionId=" + optionId;
        }
        return link;
    }

    // 수량 문자열 → 숫자
    // 값이 없으면 1개, 숫자가 아니면 0 (0 은 이후 "1개 이상" 검사에서 걸린다)
    private int parseQuantity(String quantity) {
        if (quantity == null) {
            return 1;
        }
        try {
            return Integer.parseInt(quantity.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ===== 내 주문 =====

    // 내 주문 목록
    @GetMapping
    public String list(HttpSession session, Model model) {
        model.addAttribute("orders", orderService.findMyOrders(loginMemberId(session)));
        return "order/list";
    }

    // 주문 상세 + 배송 상태 추적
    @GetMapping("/{orderId}")
    public String detail(@PathVariable("orderId") Long orderId,
                         HttpSession session,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        try {
            Order order = orderService.findMyOrder(loginMemberId(session), orderId);
            model.addAttribute("order", order);
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/orders";
        }
        model.addAttribute("steps", SHIPPING_STEPS);
        return "order/detail";
    }

    // 주문 취소 : 결제 금액 전체가 환불된다
    @PostMapping("/{orderId}/cancel")
    public String cancel(@PathVariable("orderId") Long orderId,
                         HttpSession session,
                         RedirectAttributes redirectAttributes) {
        try {
            int refund = orderService.cancelOrder(loginMemberId(session), orderId);
            redirectAttributes.addFlashAttribute("message",
                    "주문을 취소했습니다. 결제 금액 " + String.format("%,d", refund) + "원이 환불되었습니다.");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/orders/" + orderId;
    }

    // 반품 신청 : 배송완료 후 14일 이내, 하자 없는 상품만 (관리자가 검수 후 승인하면 환불된다)
    // noDefect : "하자가 없음을 확인합니다" 체크박스 (체크하지 않으면 값이 넘어오지 않는다)
    @PostMapping("/{orderId}/return")
    public String requestReturn(@PathVariable("orderId") Long orderId,
                                @RequestParam(name = "reason", required = false) String reason,
                                @RequestParam(name = "noDefect", required = false) String noDefect,
                                HttpSession session,
                                RedirectAttributes redirectAttributes) {
        boolean noDefectConfirmed = noDefect != null;
        try {
            orderService.requestReturn(loginMemberId(session), orderId, reason, noDefectConfirmed);
            redirectAttributes.addFlashAttribute("message",
                    "반품을 신청했습니다. 상품을 돌려받아 확인한 뒤 결제 금액 전체를 환불해 드립니다.");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/orders/" + orderId;
    }

    // 주문내역 삭제 : 끝난 주문(배송완료, 주문취소, 주문거절)만 내 주문내역에서 지울 수 있다
    @PostMapping("/{orderId}/delete")
    public String delete(@PathVariable("orderId") Long orderId,
                         HttpSession session,
                         RedirectAttributes redirectAttributes) {
        try {
            String orderNumber = orderService.hideMyOrder(loginMemberId(session), orderId);
            redirectAttributes.addFlashAttribute("message", "주문번호 " + orderNumber + " 주문내역을 삭제했습니다.");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/orders";
    }

    // ===== 도우미 =====

    // 로그인한 회원 번호 (로그인할 때 세션에 저장해 둔 값)
    private Long loginMemberId(HttpSession session) {
        return (Long) session.getAttribute(SessionConst.LOGIN_MEMBER_ID);
    }

    // 받는 사람, 연락처, 배송지 중 하나라도 비어 있는지 (공백만 있어도 빈 것)
    private boolean isBlank(String receiverName, String receiverPhone, String shippingAddress) {
        return receiverName.trim().isEmpty()
                || receiverPhone.trim().isEmpty()
                || shippingAddress.trim().isEmpty();
    }
}
