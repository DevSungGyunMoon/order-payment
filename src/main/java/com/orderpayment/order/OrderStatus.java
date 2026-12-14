package com.orderpayment.order;

public enum OrderStatus {
	PENDING,   // 주문 생성, 결제 전
	PAID,      // 결제 승인
	FAILED     // 결제 거절
}
