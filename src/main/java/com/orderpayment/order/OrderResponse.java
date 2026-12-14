package com.orderpayment.order;

import java.time.LocalDateTime;

public record OrderResponse(
		Long orderId,
		Long memberId,
		Long productId,
		int quantity,
		long totalAmount,
		OrderStatus status,
		LocalDateTime createdAt
) {

	public static OrderResponse from(Order order) {
		return new OrderResponse(order.getId(), order.getMemberId(), order.getProductId(), order.getQuantity(),
				order.getTotalAmount(), order.getStatus(), order.getCreatedAt());
	}
}
