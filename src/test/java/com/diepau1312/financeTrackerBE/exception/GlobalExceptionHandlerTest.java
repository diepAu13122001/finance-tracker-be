package com.diepau1312.financeTrackerBE.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;

class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void missingRequestParam_returns400NotServerError() {
    ResponseEntity<?> res = handler.handleBadRequest(
        new MissingServletRequestParameterException("year", "int"));

    assertEquals(400, res.getStatusCode().value());
    assertEquals("BAD_REQUEST", ((Map<?, ?>) res.getBody()).get("error"));
  }
}
