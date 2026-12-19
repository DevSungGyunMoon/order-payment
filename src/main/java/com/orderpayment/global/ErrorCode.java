package com.orderpayment.global;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

	PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다."),
	ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
	NOT_ENOUGH_STOCK(HttpStatus.CONFLICT, "재고가 부족합니다."),
	PG_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "결제 대행사와 통신하지 못했습니다."),
	INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
	IDEMPOTENCY_KEY_REQUIRED(HttpStatus.BAD_REQUEST, "Idempotency-Key 헤더가 필요합니다.");

	private final HttpStatus status;
	private final String message;

	ErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	public HttpStatus status() {
		return status;
	}

	public String message() {
		return message;
	}
}
