package com.diepau1312.financeTrackerBE.service.oauth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Map;

/** Gọi HTTP tới nhà cung cấp. Không log token/secret, chỉ log mã lỗi HTTP. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuthHttp {

  private static final Duration TIMEOUT = Duration.ofSeconds(10);

  private final WebClient.Builder webClientBuilder;
  private final ObjectMapper objectMapper;

  /** Ghép URL + query, mã hóa từng giá trị (URI đưa thẳng cho WebClient nên không bị mã hóa 2 lần) */
  public static String url(String base, Map<String, String> params) {
    StringBuilder sb = new StringBuilder(base);
    char sep = base.contains("?") ? '&' : '?';
    for (Map.Entry<String, String> e : params.entrySet()) {
      sb.append(sep).append(enc(e.getKey())).append('=').append(enc(e.getValue()));
      sep = '&';
    }
    return sb.toString();
  }

  private static String enc(String v) {
    return java.net.URLEncoder.encode(v, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
  }

  public JsonNode postForm(String url, Map<String, String> form) {
    LinkedMultiValueMap<String, String> body = new LinkedMultiValueMap<>();
    form.forEach(body::add);
    return call(() -> webClientBuilder.build().post().uri(java.net.URI.create(url))
        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
        .accept(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromFormData(body))
        .retrieve().bodyToMono(String.class).block(TIMEOUT), url);
  }

  public JsonNode get(String url, String bearerToken) {
    return call(() -> webClientBuilder.build().get().uri(java.net.URI.create(url))
        .accept(MediaType.APPLICATION_JSON)
        .headers(h -> { if (bearerToken != null) h.setBearerAuth(bearerToken); })
        .retrieve().bodyToMono(String.class).block(TIMEOUT), url);
  }

  private JsonNode call(java.util.function.Supplier<String> request, String url) {
    String host = java.net.URI.create(url).getHost();
    try {
      String raw = request.get();
      return objectMapper.readTree(raw == null ? "{}" : raw);
    } catch (WebClientResponseException e) {
      log.warn("OAuth: {} trả lỗi HTTP {}", host, e.getStatusCode().value());
      throw new OAuthException(OAuthException.PROVIDER_ERROR, "HTTP " + e.getStatusCode().value());
    } catch (OAuthException e) {
      throw e;
    } catch (Exception e) {
      log.warn("OAuth: gọi {} thất bại ({})", host, e.getClass().getSimpleName());
      throw new OAuthException(OAuthException.PROVIDER_ERROR, "gọi nhà cung cấp thất bại");
    }
  }
}
