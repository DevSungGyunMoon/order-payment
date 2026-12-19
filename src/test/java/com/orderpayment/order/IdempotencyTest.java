package com.orderpayment.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.orderpayment.idempotency.IdempotencyRecordRepository;
import com.orderpayment.mockpg.MockPgState;
import com.orderpayment.payment.PaymentRepository;
import com.orderpayment.product.Product;
import com.orderpayment.product.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/**
 * 3일차: 멱등성 키로 "같은 요청의 재시도"를 막는다.
 * 2일차에 재현한 문제 1번(같은 요청을 두 번 보내면 두 번 결제)이 여기서 해결된다.
 */
@SpringBootTest(
		webEnvironment = WebEnvironment.DEFINED_PORT,
		properties = {"server.port=18082", "pg.base-url=http://localhost:18082"})
@ActiveProfiles("test")
class IdempotencyTest {

	static final long PRICE = 89_000;

	@Autowired TestRestTemplate rest;
	@Autowired ProductRepository productRepository;
	@Autowired OrderRepository orderRepository;
	@Autowired PaymentRepository paymentRepository;
	@Autowired IdempotencyRecordRepository recordRepository;
	@Autowired MockPgState mockPg;

	Long productId;

	@BeforeEach
	void setUp() {
		recordRepository.deleteAll();
		paymentRepository.deleteAll();
		orderRepository.deleteAll();
		productRepository.deleteAll();
		mockPg.reset();
		productId = productRepository.save(new Product("기계식 키보드", PRICE, 10)).getId();
	}

	@Test
	@DisplayName("같은 키로 두 번 요청하면 주문과 결제는 한 번만 일어나고, 두 번째는 저장된 응답을 받는다")
	void sameKeyTwice() {
		String key = OrderTestClient.newKey();
		OrderRequest request = new OrderRequest(1L, productId, 1);

		ResponseEntity<OrderResponse> first = OrderTestClient.order(rest, key, request, OrderResponse.class);
		ResponseEntity<OrderResponse> retry = OrderTestClient.order(rest, key, request, OrderResponse.class);

		// 2일차에는 주문 2건, 178,000원이었다
		assertThat(orderRepository.count()).isEqualTo(1);
		assertThat(mockPg.charges()).hasSize(1);
		assertThat(mockPg.charges().get(0).amount()).isEqualTo(PRICE);
		assertThat(stock()).isEqualTo(9);

		// 재시도한 쪽도 처음과 똑같은 응답을 받는다. 클라이언트는 어느 쪽 응답을 받든 같은 주문을 보게 된다.
		assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(retry.getBody()).isEqualTo(first.getBody());
		assertThat(replayed(first)).isEqualTo("false");
		assertThat(replayed(retry)).isEqualTo("true");
	}

	@Test
	@DisplayName("키가 다르면 내용이 같아도 별개의 주문이다")
	void differentKeys() {
		OrderRequest request = new OrderRequest(1L, productId, 1);

		// 손님이 정말로 키보드를 두 번 사는 경우. 클라이언트가 주문마다 새 키를 만든다.
		OrderTestClient.order(rest, OrderTestClient.newKey(), request, OrderResponse.class);
		OrderTestClient.order(rest, OrderTestClient.newKey(), request, OrderResponse.class);

		assertThat(orderRepository.count()).isEqualTo(2);
		assertThat(mockPg.charges()).hasSize(2);
		assertThat(stock()).isEqualTo(8);
	}

	@Test
	@DisplayName("결제가 거절된 요청을 같은 키로 다시 보내면 결제를 다시 시도하지 않는다")
	void declinedIsAlsoRemembered() {
		String key = OrderTestClient.newKey();
		OrderRequest request = new OrderRequest(1L, productId, 1);

		mockPg.configure(true, 0);
		ResponseEntity<OrderResponse> first = OrderTestClient.order(rest, key, request, OrderResponse.class);
		assertThat(first.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);

		// 이제 PG 는 승인해 줄 상태다. 그래도 같은 키라면 예전 결과(거절)를 그대로 돌려준다.
		mockPg.configure(false, 0);
		ResponseEntity<OrderResponse> retry = OrderTestClient.order(rest, key, request, OrderResponse.class);

		assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
		assertThat(retry.getBody()).isEqualTo(first.getBody());
		assertThat(mockPg.charges()).isEmpty();
		assertThat(orderRepository.count()).isEqualTo(1);
	}

	private String replayed(ResponseEntity<?> response) {
		return response.getHeaders().getFirst(OrderController.REPLAYED_HEADER);
	}

	private int stock() {
		return productRepository.findById(productId).orElseThrow().getStock();
	}
}
