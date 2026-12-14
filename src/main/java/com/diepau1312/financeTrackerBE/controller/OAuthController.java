package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.dto.auth.AuthResponse;
import com.diepau1312.financeTrackerBE.dto.auth.OAuthExchangeRequest;
import com.diepau1312.financeTrackerBE.service.oauth.OAuthException;
import com.diepau1312.financeTrackerBE.service.oauth.OAuthProperties;
import com.diepau1312.financeTrackerBE.service.oauth.OAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Đăng nhập Google / Facebook / Apple. Nằm dưới /api/auth/** nên không cần JWT.
 * Frontend chuyển cả trang tới /start; nhà cung cấp gọi lại /callback; frontend đổi vé ở /exchange.
 */
@Tag(name = "Authentication", description = "Đăng nhập bằng mạng xã hội")
@RestController
@RequestMapping("/api/auth/oauth")
@RequiredArgsConstructor
public class OAuthController {

  static final String STATE_COOKIE = "ft_oauth_state";
  private static final String COOKIE_PATH = "/api/auth/oauth";

  private final OAuthService oauthService;
  private final OAuthProperties props;

  @Operation(summary = "Các nhà cung cấp đăng nhập đang bật")
  @GetMapping("/providers")
  public List<String> providers() {
    return oauthService.enabledProviders();
  }

  @Operation(summary = "Bắt đầu đăng nhập: chuyển hướng tới trang của nhà cung cấp")
  @GetMapping("/{provider}/start")
  public ResponseEntity<Void> start(@PathVariable String provider, HttpServletRequest request) {
    OAuthService.StartResult r;
    try {
      r = oauthService.start(provider);
    } catch (OAuthException e) {
      return redirect(props.frontendUrl + "/auth/callback#error=" + e.code(), null);
    }
    // Apple gửi kết quả bằng POST từ trang khác → cookie phải SameSite=None (bắt buộc Secure).
    // Google/Facebook quay lại bằng GET điều hướng cả trang → Lax là đủ.
    boolean secure = r.formPost() || request.isSecure() || props.backendUrl.startsWith("https://");
    ResponseCookie cookie = ResponseCookie.from(STATE_COOKIE, r.state())
        .httpOnly(true)
        .secure(secure)
        .sameSite(r.formPost() ? "None" : "Lax")
        .path(COOKIE_PATH)
        .maxAge(Duration.ofMinutes(10))
        .build();
    return redirect(r.redirectUrl(), cookie);
  }

  @Operation(summary = "Nhà cung cấp gọi lại (Google/Facebook: GET, Apple: POST form)")
  @RequestMapping(value = "/{provider}/callback", method = {RequestMethod.GET, RequestMethod.POST})
  public ResponseEntity<Void> callback(
      @PathVariable String provider,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String error,
      @RequestParam(required = false) String user,
      @CookieValue(name = STATE_COOKIE, required = false) String cookieState) {
    Map<String, String> extra = new HashMap<>();
    if (user != null) extra.put("user", user);
    String target = oauthService.complete(provider, code, state, cookieState, error, extra);
    ResponseCookie clear = ResponseCookie.from(STATE_COOKIE, "").httpOnly(true).path(COOKIE_PATH).maxAge(0).build();
    // 303: sau POST của Apple trình duyệt đổi sang GET khi tới frontend
    return ResponseEntity.status(HttpStatus.SEE_OTHER)
        .location(URI.create(target))
        .header(HttpHeaders.SET_COOKIE, clear.toString())
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .header("Referrer-Policy", "no-referrer")
        .build();
  }

  @Operation(summary = "Đổi vé dùng một lần lấy JWT")
  @PostMapping("/exchange")
  public AuthResponse exchange(@Valid @RequestBody OAuthExchangeRequest request) {
    return oauthService.exchange(request.getTicket());
  }

  private static ResponseEntity<Void> redirect(String url, ResponseCookie cookie) {
    ResponseEntity.BodyBuilder b = ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url))
        .header(HttpHeaders.CACHE_CONTROL, "no-store");
    if (cookie != null) b.header(HttpHeaders.SET_COOKIE, cookie.toString());
    return b.build();
  }
}
