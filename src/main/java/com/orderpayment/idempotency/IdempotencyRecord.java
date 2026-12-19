package com.orderpayment.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 처리가 끝난 요청의 기록. "이 키로 온 요청에는 이렇게 응답했다"를 남긴다.
 * 같은 키가 다시 오면 일을 다시 하지 않고 여기 저장된 응답을 그대로 돌려준다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IdempotencyRecord {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// 3일차 버전에는 유니크 제약이 없다. 같은 키의 요청이 동시에 오면 둘 다 통과한다(4일차에 다룬다).
	@Column(nullable = false, length = 100)
	private String idempotencyKey;

	@Column(nullable = false)
	private int responseStatus;

	@Column(nullable = false, length = 2000)
	private String responseBody;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	public IdempotencyRecord(String idempotencyKey, int responseStatus, String responseBody) {
		this.idempotencyKey = idempotencyKey;
		this.responseStatus = responseStatus;
		this.responseBody = responseBody;
		this.createdAt = LocalDateTime.now();
	}
}
