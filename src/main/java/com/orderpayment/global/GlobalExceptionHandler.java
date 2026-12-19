package com.orderpayment.global;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {
		ErrorCode code = e.errorCode();
		return ResponseEntity.status(code.status()).body(new ErrorResponse(code.name(), code.message()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
		ErrorCode code = ErrorCode.INVALID_REQUEST;
		return ResponseEntity.status(code.status()).body(new ErrorResponse(code.name(), code.message()));
	}

	@ExceptionHandler(MissingRequestHeaderException.class)
	public ResponseEntity<ErrorResponse> handleMissingHeader(MissingRequestHeaderException e) {
		ErrorCode code = ErrorCode.IDEMPOTENCY_KEY_REQUIRED;
		return ResponseEntity.status(code.status()).body(new ErrorResponse(code.name(), code.message()));
	}

	public record ErrorResponse(String code, String message) {
	}
}
