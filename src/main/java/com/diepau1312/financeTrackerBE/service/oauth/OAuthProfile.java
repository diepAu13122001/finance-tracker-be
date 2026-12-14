package com.diepau1312.financeTrackerBE.service.oauth;

/**
 * Thông tin người dùng lấy được từ nhà cung cấp sau khi đổi code.
 *
 * @param subject       mã định danh cố định ở nhà cung cấp
 * @param emailVerified nhà cung cấp xác nhận email thuộc về người này (mới được tự gộp vào tài khoản có sẵn)
 */
public record OAuthProfile(
    String provider,
    String subject,
    String email,
    boolean emailVerified,
    String firstName,
    String lastName) {
}
