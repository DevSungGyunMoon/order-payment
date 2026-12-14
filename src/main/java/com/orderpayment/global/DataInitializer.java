package com.orderpayment.global;

import com.orderpayment.product.Product;
import com.orderpayment.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// 로컬에서 바로 호출해 볼 수 있도록 상품 몇 개를 넣어 둔다. 테스트에서는 쓰지 않는다.
@Component
@Profile("!test")
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

	private final ProductRepository productRepository;

	@Override
	public void run(ApplicationArguments args) {
		if (productRepository.count() > 0) {
			return;
		}
		productRepository.save(new Product("기계식 키보드", 89_000, 100));
		productRepository.save(new Product("무선 마우스", 39_000, 100));
	}
}
