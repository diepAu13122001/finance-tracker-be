package com.diepau1312.financeTrackerBE.exception;

/** Hết lượt dùng (vd AI trong tháng) → 429. */
public class QuotaExceededException extends RuntimeException {
  public QuotaExceededException(String message) {
    super(message);
  }
}
