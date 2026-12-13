package com.diepau1312.financeTrackerBE.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import vn.payos.PayOS;

@Configuration
public class PayOSConfig {

  @Value("${payos.client-id:}")
  private String clientId;

  @Value("${payos.api-key:}")
  private String apiKey;

  @Value("${payos.checksum-key:}")
  private String checksumKey;

  /**
   * Tạo PayOS bean dùng chung — chỉ khi đã cấu hình đủ 3 khóa.
   * Chạy local không có khóa (giả lập thanh toán) thì không tạo bean,
   * ứng dụng vẫn khởi động bình thường.
   */
  @Bean
  @ConditionalOnExpression(
      "!'${payos.client-id:}'.isBlank() and !'${payos.api-key:}'.isBlank() and !'${payos.checksum-key:}'.isBlank()")
  public PayOS payOS() throws Exception {
    return new PayOS(clientId.trim(), apiKey.trim(), checksumKey.trim());
  }
}
