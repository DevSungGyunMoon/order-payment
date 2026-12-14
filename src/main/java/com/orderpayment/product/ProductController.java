package com.orderpayment.product;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

	private final ProductRepository productRepository;

	@GetMapping
	public List<ProductResponse> list() {
		return productRepository.findAll().stream().map(ProductResponse::from).toList();
	}

	public record ProductResponse(Long id, String name, long price, int stock) {

		static ProductResponse from(Product product) {
			return new ProductResponse(product.getId(), product.getName(), product.getPrice(), product.getStock());
		}
	}
}
