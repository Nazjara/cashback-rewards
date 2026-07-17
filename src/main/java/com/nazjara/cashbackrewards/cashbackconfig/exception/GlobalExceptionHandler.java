package com.nazjara.cashbackrewards.cashbackconfig.exception;

import com.nazjara.cashbackrewards.earning.exception.InvalidPurchaseAmountException;
import com.nazjara.cashbackrewards.refund.exception.RefundOwnershipMismatchException;

import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import lombok.extern.slf4j.Slf4j;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  /**
   * Maps a {@link MerchantNotFoundException} to a 404 response, distinguishing "merchant doesn't exist"
   * from "merchant exists but has no configuration" via the {@code title}.
   *
   * @param ex the thrown exception
   * @return a 404 {@link ProblemDetail} titled "Merchant not found"
   */
  @ExceptionHandler(MerchantNotFoundException.class)
  public ProblemDetail handleMerchantNotFound(MerchantNotFoundException ex) {
    log.warn("Merchant not found: {}", ex.getMessage());
    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    problem.setTitle("Merchant not found");
    return problem;
  }

  /**
   * Maps a {@link NoConfigurationFoundException} to a 404 response.
   *
   * @param ex the thrown exception
   * @return a 404 {@link ProblemDetail} titled "No configuration"
   */
  @ExceptionHandler(NoConfigurationFoundException.class)
  public ProblemDetail handleNoConfigurationFound(NoConfigurationFoundException ex) {
    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    problem.setTitle("No configuration");
    return problem;
  }

  /**
   * Maps a {@link NoActiveConfigurationException} to a 400 response.
   *
   * @param ex the thrown exception
   * @return a 400 {@link ProblemDetail} titled "No configuration to change"
   */
  @ExceptionHandler(NoActiveConfigurationException.class)
  public ProblemDetail handleNoActiveConfiguration(NoActiveConfigurationException ex) {
    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    problem.setTitle("No configuration to change");
    return problem;
  }

  /**
   * Maps an {@link InvalidConfigChangeException} to a 400 response.
   *
   * @param ex the thrown exception
   * @return a 400 {@link ProblemDetail} titled "Invalid configuration change"
   */
  @ExceptionHandler(InvalidConfigChangeException.class)
  public ProblemDetail handleInvalidConfigChange(InvalidConfigChangeException ex) {
    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    problem.setTitle("Invalid configuration change");
    return problem;
  }

  /**
   * Maps an {@link InvalidPurchaseAmountException} to a 400 response.
   *
   * @param ex the thrown exception
   * @return a 400 {@link ProblemDetail} titled "Invalid purchase amount"
   */
  @ExceptionHandler(InvalidPurchaseAmountException.class)
  public ProblemDetail handleInvalidPurchaseAmount(InvalidPurchaseAmountException ex) {
    log.warn("Invalid purchase amount: {}", ex.getMessage());
    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    problem.setTitle("Invalid purchase amount");
    return problem;
  }

  /**
   * Maps a {@link RefundOwnershipMismatchException} to a 404 response.
   *
   * @param ex the thrown exception
   * @return a 404 {@link ProblemDetail} titled "Cashback entry not found"
   */
  @ExceptionHandler(RefundOwnershipMismatchException.class)
  public ProblemDetail handleRefundOwnershipMismatch(RefundOwnershipMismatchException ex) {
    log.warn("Refund ownership mismatch: {}", ex.getMessage());
    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    problem.setTitle("Cashback entry not found");
    return problem;
  }

  /**
   * Maps bean-validation failures to a 400 response listing each field error.
   *
   * @param ex the thrown validation exception
   * @param headers the response headers
   * @param status the resolved HTTP status
   * @param request the current web request
   * @return a 400 response body containing a {@link ProblemDetail} titled "Validation failed"
   */
  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                 HttpHeaders headers,
                                                                 HttpStatusCode status,
                                                                 WebRequest request) {
    var detail = ex.getBindingResult().getFieldErrors().stream()
        .map(error -> error.getField() + ": " + error.getDefaultMessage())
        .collect(Collectors.joining("; "));

    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    problem.setTitle("Validation failed");
    return ResponseEntity.badRequest().body(problem);
  }
}
