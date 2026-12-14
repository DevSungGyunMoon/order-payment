package com.orderpayment.mockpg;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;

/**
 * 모의 PG 의 상태. 실제 PG 라면 PG 회사 서버에 있을 "실제로 돈이 빠져나간 기록"에 해당한다.
 * 우리 DB 의 결제 기록과 이 기록이 어긋나는지를 보는 것이 실험의 기준이다.
 */
@Component
public class MockPgState {

	public record Charge(String transactionId, Long orderId, long amount) {
	}

	private final List<Charge> charges = new CopyOnWriteArrayList<>();

	private volatile boolean declineAll = false;   // true 면 모든 결제를 거절한다
	private volatile long delayAfterChargeMs = 0;  // 돈을 뺀 "뒤에" 응답을 늦춘다 (타임아웃 재현용)

	public void record(Charge charge) {
		charges.add(charge);
	}

	public List<Charge> charges() {
		return List.copyOf(charges);
	}

	public List<Charge> chargesOf(Long orderId) {
		return charges.stream().filter(c -> c.orderId().equals(orderId)).toList();
	}

	public boolean declineAll() {
		return declineAll;
	}

	public long delayAfterChargeMs() {
		return delayAfterChargeMs;
	}

	public void configure(boolean declineAll, long delayAfterChargeMs) {
		this.declineAll = declineAll;
		this.delayAfterChargeMs = delayAfterChargeMs;
	}

	public void reset() {
		charges.clear();
		configure(false, 0);
	}
}
