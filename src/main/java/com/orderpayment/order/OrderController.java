package com.orderpayment.order;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

	private final OrderService orderService;

	// 결제 승인: 201, 결제 거절: 402. 두 경우 모두 주문은 저장되고 본문에 주문 상태가 담긴다.
	@PostMapping
	public ResponseEntity<OrderResponse> placeOrder(@Valid @RequestBody OrderRequest request) {
		Order order = orderService.placeOrder(request);
		HttpStatus status = order.getStatus() == OrderStatus.PAID ? HttpStatus.CREATED : HttpStatus.PAYMENT_REQUIRED;
		return ResponseEntity.status(status).body(OrderResponse.from(order));
	}

	@GetMapping("/{orderId}")
	public OrderResponse findOrder(@PathVariable Long orderId) {
		return OrderResponse.from(orderService.findOrder(orderId));
	}
}
