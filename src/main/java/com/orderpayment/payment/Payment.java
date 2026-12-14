package com.orderpayment.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long orderId;

	@Column(nullable = false)
	private long amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PaymentStatus status;

	// PG 가 발급한 거래 번호. 거절된 결제에는 없다.
	private String pgTransactionId;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	public static Payment approved(Long orderId, long amount, String pgTransactionId) {
		Payment payment = of(orderId, amount, PaymentStatus.APPROVED);
		payment.pgTransactionId = pgTransactionId;
		return payment;
	}

	public static Payment failed(Long orderId, long amount) {
		return of(orderId, amount, PaymentStatus.FAILED);
	}

	private static Payment of(Long orderId, long amount, PaymentStatus status) {
		Payment payment = new Payment();
		payment.orderId = orderId;
		payment.amount = amount;
		payment.status = status;
		payment.createdAt = LocalDateTime.now();
		return payment;
	}
}
