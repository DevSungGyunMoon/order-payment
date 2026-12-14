package com.orderpayment.product;

import com.orderpayment.global.BusinessException;
import com.orderpayment.global.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private long price;

	@Column(nullable = false)
	private int stock;

	public Product(String name, long price, int stock) {
		this.name = name;
		this.price = price;
		this.stock = stock;
	}

	public void decreaseStock(int quantity) {
		if (stock < quantity) {
			throw new BusinessException(ErrorCode.NOT_ENOUGH_STOCK);
		}
		stock -= quantity;
	}

	public void increaseStock(int quantity) {
		stock += quantity;
	}
}
