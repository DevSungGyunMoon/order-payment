package com.orderpayment.order;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// 회원 인증은 이 프로젝트의 주제가 아니라서 memberId 를 요청 본문으로 받는다.
public record OrderRequest(
		@NotNull Long memberId,
		@NotNull Long productId,
		@Min(1) int quantity
) {
}
