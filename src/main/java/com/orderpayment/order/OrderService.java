package com.orderpayment.order;

import com.orderpayment.global.BusinessException;
import com.orderpayment.global.ErrorCode;
import com.orderpayment.payment.Payment;
import com.orderpayment.payment.PaymentRepository;
import com.orderpayment.pg.PgClient;
import com.orderpayment.pg.PgPaymentResult;
import com.orderpayment.product.Product;
import com.orderpayment.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderService {

	private final ProductRepository productRepository;
	private final OrderRepository orderRepository;
	private final PaymentRepository paymentRepository;
	private final PgClient pgClient;

	/**
	 * 1일차 기준선: 재고 차감, 주문 저장, PG 결제, 결제 기록을 한 트랜잭션에서 순서대로 처리한다.
	 *
	 * 일부러 가장 단순하게 짰다. 이 코드는 두 가지 상황에서 돈이 어긋난다.
	 *  1) 같은 주문 요청이 두 번 들어오면 주문도 결제도 두 번 일어난다.
	 *  2) PG 가 결제는 했는데 응답이 늦으면, 여기서는 예외로 롤백되어 주문이 사라지고 결제만 남는다.
	 * 2일차에 이 두 상황을 테스트로 재현하고, 이후 멱등성 키로 고친다.
	 */
	@Transactional
	public Order placeOrder(OrderRequest request) {
		Product product = productRepository.findByIdForUpdate(request.productId())
				.orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND));
		product.decreaseStock(request.quantity());

		Order order = orderRepository.save(
				Order.create(request.memberId(), product.getId(), request.quantity(), product.getPrice()));

		PgPaymentResult result = pgClient.pay(order.getId(), order.getTotalAmount());

		if (result.approved()) {
			paymentRepository.save(Payment.approved(order.getId(), order.getTotalAmount(), result.transactionId()));
			order.markPaid();
		} else {
			paymentRepository.save(Payment.failed(order.getId(), order.getTotalAmount()));
			order.markFailed();
			product.increaseStock(request.quantity());   // 결제가 거절됐으니 잡아 둔 재고를 돌려놓는다
		}
		return order;
	}

	@Transactional(readOnly = true)
	public Order findOrder(Long orderId) {
		return orderRepository.findById(orderId)
				.orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
	}
}
