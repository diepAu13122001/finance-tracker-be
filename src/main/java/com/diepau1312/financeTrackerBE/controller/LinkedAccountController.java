package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.dto.user.LinkedAccountsResponse;
import com.diepau1312.financeTrackerBE.service.oauth.LinkedAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** Tài khoản mạng xã hội đã liên kết (cần JWT, chỉ dữ liệu của chính mình). */
@Tag(name = "User")
@RestController
@RequestMapping("/api/users/me/identities")
@RequiredArgsConstructor
public class LinkedAccountController {

  private final LinkedAccountService service;

  @Operation(summary = "Danh sách tài khoản mạng xã hội đã liên kết")
  @GetMapping
  public LinkedAccountsResponse list() {
    return service.list();
  }

  @Operation(summary = "Gỡ liên kết một nhà cung cấp")
  @DeleteMapping("/{provider}")
  public LinkedAccountsResponse unlink(@PathVariable String provider) {
    return service.unlink(provider);
  }
}
