package com.orderpayment.pg;

// PG 가 돌려주는 결제 결과. status 는 APPROVED 또는 DECLINED.
public record PgPaymentResult(String transactionId, String status) {

	public boolean approved() {
		return "APPROVED".equals(status);
	}
}
