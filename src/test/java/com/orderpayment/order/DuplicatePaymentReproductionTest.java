package com.orderpayment.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.orderpayment.idempotency.IdempotencyRecordRepository;
import com.orderpayment.mockpg.MockPgState;
import com.orderpayment.payment.PaymentRepository;
import com.orderpayment.product.Product;
import com.orderpayment.product.ProductRepository;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
 * 아직 고치지 못한 문제의 재현.
 *
 * 이 테스트들은 "잘못된 결과가 실제로 나온다"는 것을 확인한다. 즉 통과하면 버그가 있다는 뜻이다.
 * 문제를 고치면 해당 테스트를 여기서 빼고, 올바른 기대값으로 바꿔 다른 테스트 클래스로 옮긴다.
 *
 *  - 2일차에 재현한 1번(같은 요청을 순서대로 두 번)은 3일차에 고쳐서 IdempotencyTest 로 옮겼다.
 *  - 여기 남은 세 가지는 멱등성 키를 붙였는데도 여전히 돈이 어긋나는 경우다.
 *
 * 판정은 항상 두 기록을 비교해서 한다.
 *  - 우리 DB 의 주문·결제 기록: 우리가 알고 있는 것
 *  - 모의 PG 의 청구 기록: 실제로 빠져나간 돈
 */
@SpringBootTest(
		webEnvironment = WebEnvironment.DEFINED_PORT,
		properties = {
				"server.port=18081",
				"pg.base-url=http://localhost:18081",
				"pg.read-timeout=500ms"   // 타임아웃 재현을 빨리 하려고 짧게 잡는다
		})
@ActiveProfiles("test")
class DuplicatePaymentReproductionTest {

	static final long PRICE = 89_000;
	static final long PG_DELAY_MS = 1_500;   // 읽기 타임아웃(500ms)보다 길게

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
	@DisplayName("[재현] 같은 키의 요청이 동시에 들어오면 둘 다 처리되어 두 번 결제된다")
	void sameKeyConcurrently() throws InterruptedException {
		String key = OrderTestClient.newKey();
		OrderRequest request = new OrderRequest(1L, productId, 1);
		// 첫 요청이 처리되는 동안 두 번째 요청이 확실히 도착하도록 PG 를 조금 느리게 한다 (타임아웃보다는 짧게)
		mockPg.configure(false, 200);

		int clicks = 2;
		ExecutorService pool = Executors.newFixedThreadPool(clicks);
		CountDownLatch ready = new CountDownLatch(clicks);
		CountDownLatch start = new CountDownLatch(1);
		CountDownLatch done = new CountDownLatch(clicks);

		for (int i = 0; i < clicks; i++) {
			pool.submit(() -> {
				ready.countDown();
				try {
					start.await();
					OrderTestClient.order(rest, key, request, OrderResponse.class);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				} finally {
					done.countDown();
				}
			});
		}
		ready.await();
		start.countDown();   // 두 요청을 동시에 출발시킨다
		assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
		pool.shutdown();

		// 두 요청 모두 "이 키의 기록이 없다"를 확인한 뒤에 처리를 시작했다.
		// 기록은 처리가 끝나야 저장되므로, 확인과 저장 사이의 틈으로 둘 다 통과한다.
		assertThat(orderRepository.count()).isEqualTo(2);
		assertThat(mockPg.charges()).hasSize(2);
		assertThat(totalCharged()).isEqualTo(2 * PRICE);
	}

	@Test
	@DisplayName("[재현] PG 가 돈을 뺀 뒤 응답이 늦으면 주문은 사라지고 청구만 남는다")
	void chargedButOrderRolledBack() {
		mockPg.configure(false, PG_DELAY_MS);

		ResponseEntity<String> response = OrderTestClient.order(rest, OrderTestClient.newKey(),
				new OrderRequest(1L, productId, 1), String.class);

		// 우리 서버는 타임아웃으로 실패를 응답하고 트랜잭션을 롤백했다
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
		assertThat(orderRepository.count()).isZero();
		assertThat(paymentRepository.count()).isZero();
		assertThat(stock()).isEqualTo(10);

		// 그런데 PG 에서는 이미 돈이 빠져나갔다. 우리 DB 에는 이 결제의 흔적이 전혀 없다.
		assertThat(mockPg.charges()).hasSize(1);
		assertThat(totalCharged()).isEqualTo(PRICE);
	}

	@Test
	@DisplayName("[재현] 타임아웃 뒤 같은 키로 재시도해도 주문은 1건인데 돈은 두 번 빠진다")
	void retryAfterTimeoutChargesTwice() {
		String key = OrderTestClient.newKey();
		OrderRequest request = new OrderRequest(1L, productId, 1);

		mockPg.configure(false, PG_DELAY_MS);
		ResponseEntity<String> first = OrderTestClient.order(rest, key, request, String.class);
		assertThat(first.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);

		// 손님은 "실패"를 봤으니 다시 시도한다. 같은 키를 보냈지만, 실패한 요청은 기록이 남지 않아 새 요청으로 처리된다.
		mockPg.configure(false, 0);
		ResponseEntity<OrderResponse> retry = OrderTestClient.order(rest, key, request, OrderResponse.class);
		assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.CREATED);

		// 우리 DB: 주문 1건, 결제 1건. PG: 청구 2건. 손님은 키보드 하나에 178,000원을 냈다.
		assertThat(orderRepository.count()).isEqualTo(1);
		assertThat(paymentRepository.count()).isEqualTo(1);
		assertThat(mockPg.charges()).hasSize(2);
		assertThat(totalCharged()).isEqualTo(2 * PRICE);
	}

	private long totalCharged() {
		List<MockPgState.Charge> charges = mockPg.charges();
		return charges.stream().mapToLong(MockPgState.Charge::amount).sum();
	}

	private int stock() {
		return productRepository.findById(productId).orElseThrow().getStock();
	}
}
