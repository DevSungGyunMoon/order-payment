package com.orderpayment.order;

import java.util.UUID;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

// 테스트에서 주문 요청을 보낼 때 쓰는 도우미. 멱등성 키 헤더를 붙여 준다.
final class OrderTestClient {

	private OrderTestClient() {
	}

	static String newKey() {
		return UUID.randomUUID().toString();
	}

	static <T> ResponseEntity<T> order(TestRestTemplate rest, String idempotencyKey, OrderRequest request,
			Class<T> responseType) {
		HttpHeaders headers = new HttpHeaders();
		headers.set(OrderController.IDEMPOTENCY_KEY_HEADER, idempotencyKey);
		return rest.postForEntity("/api/orders", new HttpEntity<>(request, headers), responseType);
	}
}
