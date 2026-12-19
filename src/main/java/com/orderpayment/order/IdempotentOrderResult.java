package com.orderpayment.order;

// replayed 가 true 면 이번 요청으로 처리한 결과가 아니라, 예전에 저장해 둔 응답이다.
public record IdempotentOrderResult(int status, OrderResponse body, boolean replayed) {
}
