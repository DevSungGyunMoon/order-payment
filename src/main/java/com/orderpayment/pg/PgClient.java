package com.orderpayment.pg;

import com.orderpayment.global.BusinessException;
import com.orderpayment.global.ErrorCode;
import java.util.Map;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 결제 대행사(PG) 호출 담당.
 *
 * 타임아웃을 반드시 건다. 걸지 않으면 PG 가 느려질 때 요청 스레드가 무한정 붙잡힌다.
 * 다만 읽기 타임아웃이 났다고 결제가 안 된 것은 아니다. PG 는 이미 돈을 뺐을 수 있다.
 * 이 "결과를 모르는 상태"가 이 프로젝트에서 다룰 핵심 문제 중 하나다.
 */
@Component
public class PgClient {

	private final RestClient restClient;

	public PgClient(PgProperties properties) {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(properties.connectTimeout());
		factory.setReadTimeout(properties.readTimeout());
		this.restClient = RestClient.builder()
				.baseUrl(properties.baseUrl())
				.requestFactory(factory)
				.build();
	}

	public PgPaymentResult pay(Long orderId, long amount) {
		try {
			return restClient.post()
					.uri("/mock-pg/payments")
					.body(Map.of("orderId", orderId, "amount", amount))
					.retrieve()
					.body(PgPaymentResult.class);
		} catch (RestClientException e) {
			throw new BusinessException(ErrorCode.PG_UNAVAILABLE, e);
		}
	}
}
