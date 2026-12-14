package com.diepau1312.financeTrackerBE.util;

import java.time.LocalDate;
import java.time.ZoneId;

/** Ngày giờ theo múi giờ Việt Nam (server Railway chạy UTC). */
public final class VnTime {
  public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private VnTime() {
  }

  public static LocalDate today() {
    return LocalDate.now(ZONE);
  }
}
