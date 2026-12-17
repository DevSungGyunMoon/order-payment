package com.orderpayment.order;

import static org.assertj.core.api.Assertions.assertThat;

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
 * 2일차: 지금 코드에서 돈이 어긋나는 상황을 재현한다.
 *
 * 이 테스트들은 "잘못된 결과가 실제로 나온다"는 것을 확인한다. 즉 통과하면 버그가 있다는 뜻이다.
 * 멱등성 키를 구현하고 나면 각 테스트의 기대값을 올바른 값으로 바꾼다.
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
	@Autowired MockPgState mockPg;

	Long productId;

	@BeforeEach
	void setUp() {
		paymentRepository.deleteAll();
		orderRepository.deleteAll();
		productRepository.deleteAll();
		mockPg.reset();
		productId = productRepository.save(new Product("기계식 키보드", PRICE, 10)).getId();
	}

	@Test
	@DisplayName("[재현] 같은 주문 요청을 두 번 보내면 주문도 결제도 두 번 된다")
	void sameRequestTwice() {
		OrderRequest request = new OrderRequest(1L, productId, 1);

		// 손님은 한 번 주문했다. 응답이 늦어 앱이 같은 요청을 한 번 더 보냈다고 가정한다.
		ResponseEntity<OrderResponse> first = rest.postForEntity("/api/orders", request, OrderResponse.class);
		ResponseEntity<OrderResponse> retry = rest.postForEntity("/api/orders", request, OrderResponse.class);

		assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.CREATED);

		// 손님 의도: 주문 1건, 89,000원. 실제: 주문 2건, 178,000원.
		assertThat(orderRepository.count()).isEqualTo(2);
		assertThat(mockPg.charges()).hasSize(2);
		assertThat(totalCharged()).isEqualTo(2 * PRICE);
		assertThat(stock()).isEqualTo(8);
	}

	@Test
	@DisplayName("[재현] 버튼을 연달아 눌러 같은 요청이 동시에 들어와도 두 번 결제된다")
	void sameRequestConcurrently() throws InterruptedException {
		OrderRequest request = new OrderRequest(1L, productId, 1);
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
					rest.postForEntity("/api/orders", request, OrderResponse.class);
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

		// 재고 락은 "재고가 음수가 되는 것"만 막는다. 같은 요청인지는 구분하지 못한다.
		assertThat(orderRepository.count()).isEqualTo(2);
		assertThat(mockPg.charges()).hasSize(2);
	}

	@Test
	@DisplayName("[재현] PG 가 돈을 뺀 뒤 응답이 늦으면 주문은 사라지고 청구만 남는다")
	void chargedButOrderRolledBack() {
		mockPg.configure(false, PG_DELAY_MS);

		ResponseEntity<String> response = rest.postForEntity("/api/orders",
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
	@DisplayName("[재현] 타임아웃 뒤 다시 주문하면 주문은 1건인데 돈은 두 번 빠진다")
	void retryAfterTimeoutChargesTwice() {
		OrderRequest request = new OrderRequest(1L, productId, 1);

		mockPg.configure(false, PG_DELAY_MS);
		ResponseEntity<String> first = rest.postForEntity("/api/orders", request, String.class);
		assertThat(first.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);

		// 손님은 "실패"를 봤으니 당연히 다시 시도한다. 이번에는 PG 가 정상이다.
		mockPg.configure(false, 0);
		ResponseEntity<OrderResponse> retry = rest.postForEntity("/api/orders", request, OrderResponse.class);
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
