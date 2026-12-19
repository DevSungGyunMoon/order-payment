package com.orderpayment.order;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

	public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
	public static final String REPLAYED_HEADER = "Idempotent-Replayed";

	private final IdempotentOrderFacade idempotentOrderFacade;
	private final OrderService orderService;

	/**
	 * 결제 승인: 201, 결제 거절: 402. 두 경우 모두 주문은 저장되고 본문에 주문 상태가 담긴다.
	 *
	 * Idempotency-Key 헤더는 필수다. 클라이언트가 "주문하기를 누른 한 번"마다 새 값을 만들어 보내고,
	 * 재시도할 때는 같은 값을 다시 보낸다. 서버는 이 값으로 같은 요청인지 알아본다.
	 */
	@PostMapping
	public ResponseEntity<OrderResponse> placeOrder(
			@RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
			@Valid @RequestBody OrderRequest request) {
		IdempotentOrderResult result = idempotentOrderFacade.placeOrder(idempotencyKey, request);
		return ResponseEntity.status(result.status())
				.header(REPLAYED_HEADER, String.valueOf(result.replayed()))
				.body(result.body());
	}

	@GetMapping("/{orderId}")
	public OrderResponse findOrder(@PathVariable Long orderId) {
		return OrderResponse.from(orderService.findOrder(orderId));
	}
}
