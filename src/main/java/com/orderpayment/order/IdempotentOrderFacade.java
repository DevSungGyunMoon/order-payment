package com.orderpayment.order;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpayment.idempotency.IdempotencyRecord;
import com.orderpayment.idempotency.IdempotencyRecordRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 멱등성 키 처리 (3일차 버전).
 *
 *  1. 이 키로 처리한 기록이 있는지 찾는다.
 *  2. 있으면 일을 다시 하지 않고 저장해 둔 응답을 돌려준다.
 *  3. 없으면 주문을 처리하고, 그 응답을 키와 함께 저장한다.
 *
 * 순서대로 오는 재시도는 이걸로 막힌다. 아직 남은 구멍은 두 가지다.
 *  - 1번과 3번 사이에 같은 키의 요청이 또 들어오면 둘 다 "기록 없음"으로 보고 통과한다. (4일차)
 *  - PG 타임아웃처럼 예외로 끝난 요청은 기록이 남지 않아, 재시도하면 다시 결제한다. (5일차)
 */
@Component
@RequiredArgsConstructor
public class IdempotentOrderFacade {

	private final OrderService orderService;
	private final IdempotencyRecordRepository recordRepository;
	private final ObjectMapper objectMapper;

	public IdempotentOrderResult placeOrder(String idempotencyKey, OrderRequest request) {
		Optional<IdempotencyRecord> saved = recordRepository.findFirstByIdempotencyKey(idempotencyKey);
		if (saved.isPresent()) {
			IdempotencyRecord record = saved.get();
			return new IdempotentOrderResult(record.getResponseStatus(), read(record.getResponseBody()), true);
		}

		Order order = orderService.placeOrder(request);

		// 결제 승인(201)뿐 아니라 결제 거절(402)도 저장한다.
		// 거절된 요청을 같은 키로 다시 보내도 결제를 다시 시도하지 않게 하기 위해서다.
		OrderResponse body = OrderResponse.from(order);
		int status = order.getStatus() == OrderStatus.PAID
				? HttpStatus.CREATED.value()
				: HttpStatus.PAYMENT_REQUIRED.value();
		recordRepository.save(new IdempotencyRecord(idempotencyKey, status, write(body)));
		return new IdempotentOrderResult(status, body, false);
	}

	private String write(OrderResponse body) {
		try {
			return objectMapper.writeValueAsString(body);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("응답을 저장용 문자열로 바꾸지 못했습니다.", e);
		}
	}

	private OrderResponse read(String json) {
		try {
			return objectMapper.readValue(json, OrderResponse.class);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("저장된 응답을 읽지 못했습니다.", e);
		}
	}
}
