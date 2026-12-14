package com.orderpayment.mockpg;

import com.orderpayment.mockpg.MockPgState.Charge;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 실제 PG 대신 쓰는 모의 PG. 거절과 지연을 원하는 대로 켤 수 있어 장애 상황을 재현할 수 있다.
 * 같은 애플리케이션 안에 있지만 주문 쪽에서는 HTTP 로만 호출하므로 타임아웃이 실제로 발생한다.
 */
@RestController
@RequestMapping("/mock-pg")
@RequiredArgsConstructor
public class MockPgController {

	private final MockPgState state;

	public record PayRequest(Long orderId, long amount) {
	}

	public record PayResponse(String transactionId, String status) {
	}

	public record ConfigRequest(boolean declineAll, long delayAfterChargeMs) {
	}

	@PostMapping("/payments")
	public PayResponse pay(@RequestBody PayRequest request) throws InterruptedException {
		if (state.declineAll()) {
			return new PayResponse(null, "DECLINED");
		}
		String transactionId = UUID.randomUUID().toString();
		state.record(new Charge(transactionId, request.orderId(), request.amount()));   // 여기서 돈이 빠져나간다

		long delay = state.delayAfterChargeMs();
		if (delay > 0) {
			Thread.sleep(delay);   // 돈은 이미 뺐는데 응답이 늦는 상황
		}
		return new PayResponse(transactionId, "APPROVED");
	}

	@GetMapping("/payments")
	public List<Charge> charges() {
		return state.charges();
	}

	@PutMapping("/config")
	public void configure(@RequestBody ConfigRequest request) {
		state.configure(request.declineAll(), request.delayAfterChargeMs());
	}

	@DeleteMapping("/payments")
	public void reset() {
		state.reset();
	}
}
