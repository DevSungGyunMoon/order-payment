package com.orderpayment.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "orders")   // order 는 SQL 예약어라 테이블 이름을 따로 준다
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long memberId;

	@Column(nullable = false)
	private Long productId;

	@Column(nullable = false)
	private int quantity;

	@Column(nullable = false)
	private long totalAmount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private OrderStatus status;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	public static Order create(Long memberId, Long productId, int quantity, long unitPrice) {
		Order order = new Order();
		order.memberId = memberId;
		order.productId = productId;
		order.quantity = quantity;
		order.totalAmount = unitPrice * quantity;
		order.status = OrderStatus.PENDING;
		order.createdAt = LocalDateTime.now();
		return order;
	}

	public void markPaid() {
		this.status = OrderStatus.PAID;
	}

	public void markFailed() {
		this.status = OrderStatus.FAILED;
	}
}
