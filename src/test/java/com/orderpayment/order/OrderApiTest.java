package com.orderpayment.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.orderpayment.idempotency.IdempotencyRecordRepository;
import com.orderpayment.mockpg.MockPgState;
import com.orderpayment.payment.Payment;
import com.orderpayment.payment.PaymentRepository;
import com.orderpayment.payment.PaymentStatus;
import com.orderpayment.product.Product;
import com.orderpayment.product.ProductRepository;
import java.util.List;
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
 * 실제 포트를 띄우고 HTTP 로 호출한다. 주문 서비스가 모의 PG 를 HTTP 로 부르기 때문에
 * 서버가 실제로 떠 있어야 하고, 포트도 미리 알아야 해서 고정 포트를 쓴다.
 */
@SpringBootTest(
		webEnvironment = WebEnvironment.DEFINED_PORT,
		properties = {"server.port=18080", "pg.base-url=http://localhost:18080"})
@ActiveProfiles("test")
class OrderApiTest {

	@Autowired TestRestTemplate rest;
	@Autowired ProductRepository productRepository;
	@Autowired OrderRepository orderRepository;
	@Autowired PaymentRepository paymentRepository;
	@Autowired MockPgState mockPg;
	@Autowired IdempotencyRecordRepository recordRepository;

	Long productId;

	@BeforeEach
	void setUp() {
		recordRepository.deleteAll();
		paymentRepository.deleteAll();
		orderRepository.deleteAll();
		productRepository.deleteAll();
		mockPg.reset();
		productId = productRepository.save(new Product("기계식 키보드", 89_000, 10)).getId();
	}

	@Test
	@DisplayName("주문하면 결제가 승인되고 재고가 줄어든다")
	void placeOrder() {
		ResponseEntity<OrderResponse> response = order(2);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		OrderResponse body = response.getBody();
		assertThat(body.status()).isEqualTo(OrderStatus.PAID);
		assertThat(body.totalAmount()).isEqualTo(178_000);

		assertThat(stock()).isEqualTo(8);

		// 우리 DB 의 결제 기록과 PG 쪽 실제 청구 기록이 한 건씩 일치해야 한다
		List<Payment> payments = paymentRepository.findByOrderId(body.orderId());
		assertThat(payments).hasSize(1);
		assertThat(payments.get(0).getStatus()).isEqualTo(PaymentStatus.APPROVED);
		assertThat(mockPg.chargesOf(body.orderId())).hasSize(1);
		assertThat(payments.get(0).getPgTransactionId())
				.isEqualTo(mockPg.chargesOf(body.orderId()).get(0).transactionId());
	}

	@Test
	@DisplayName("PG 가 결제를 거절하면 주문은 FAILED 로 남고 재고는 그대로다")
	void paymentDeclined() {
		mockPg.configure(true, 0);

		ResponseEntity<OrderResponse> response = order(2);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
		assertThat(response.getBody().status()).isEqualTo(OrderStatus.FAILED);
		assertThat(stock()).isEqualTo(10);
		assertThat(mockPg.charges()).isEmpty();
	}

	@Test
	@DisplayName("재고보다 많이 주문하면 409 이고 결제는 시도하지 않는다")
	void notEnoughStock() {
		ResponseEntity<String> response = OrderTestClient.order(rest, OrderTestClient.newKey(),
				new OrderRequest(1L, productId, 11), String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(orderRepository.count()).isZero();
		assertThat(mockPg.charges()).isEmpty();
	}

	@Test
	@DisplayName("주문을 ID 로 조회한다")
	void findOrder() {
		Long orderId = order(1).getBody().orderId();

		ResponseEntity<OrderResponse> response = rest.getForEntity("/api/orders/" + orderId, OrderResponse.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().status()).isEqualTo(OrderStatus.PAID);
	}

	@Test
	@DisplayName("Idempotency-Key 헤더 없이 주문하면 400 이고 아무 일도 하지 않는다")
	void missingIdempotencyKey() {
		ResponseEntity<String> response = rest.postForEntity("/api/orders",
				new OrderRequest(1L, productId, 1), String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(orderRepository.count()).isZero();
		assertThat(mockPg.charges()).isEmpty();
	}

	private ResponseEntity<OrderResponse> order(int quantity) {
		return OrderTestClient.order(rest, OrderTestClient.newKey(),
				new OrderRequest(1L, productId, quantity), OrderResponse.class);
	}

	private int stock() {
		return productRepository.findById(productId).orElseThrow().getStock();
	}
}
