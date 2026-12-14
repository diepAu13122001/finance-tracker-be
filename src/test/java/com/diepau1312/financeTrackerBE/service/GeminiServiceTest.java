package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.ai.AIParseResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("GeminiService Tests")
@MockitoSettings(strictness = Strictness.LENIENT)
class GeminiServiceTest {

  private final ObjectMapper objectMapper = new ObjectMapper();

  /** WebClient giả: trả body cho trước, hoặc ném lỗi nếu error != null. */
  @SuppressWarnings({"unchecked", "rawtypes"})
  private WebClient.Builder fakeClient(String body, RuntimeException error) {
    WebClient.Builder builder = mock(WebClient.Builder.class);
    WebClient client = mock(WebClient.class);
    WebClient.RequestBodyUriSpec uriSpec = mock(WebClient.RequestBodyUriSpec.class);
    WebClient.RequestBodySpec bodySpec = mock(WebClient.RequestBodySpec.class);
    WebClient.RequestHeadersSpec headersSpec = mock(WebClient.RequestHeadersSpec.class);
    WebClient.ResponseSpec responseSpec = mock(WebClient.ResponseSpec.class);

    when(builder.build()).thenReturn(client);
    when(client.post()).thenReturn(uriSpec);
    when(uriSpec.uri(anyString())).thenReturn(bodySpec);
    when(bodySpec.headers(any())).thenReturn(bodySpec);
    when(bodySpec.bodyValue(any())).thenReturn(headersSpec);
    when(headersSpec.retrieve()).thenReturn(responseSpec);
    when(responseSpec.onStatus(any(), any())).thenReturn(responseSpec);
    when(responseSpec.bodyToMono(String.class))
        .thenReturn(error != null ? Mono.error(error) : Mono.just(body));
    return builder;
  }

  private GeminiService service(WebClient.Builder builder, String key) {
    GeminiService s = new GeminiService(builder, objectMapper);
    ReflectionTestUtils.setField(s, "apiKey", key);
    return s;
  }

  @Test
  @DisplayName("chưa cấu hình GEMINI_API_KEY → báo lỗi thân thiện, không gọi Gemini")
  void parseTransaction_noServerKey_returnsFriendlyError() {
    WebClient.Builder builder = mock(WebClient.Builder.class);

    AIParseResponse result = service(builder, "").parseTransaction("ăn sáng 45k");

    assertThat(result.isSuccess()).isFalse();
    assertThat(result.getErrorMessage()).isNotBlank().doesNotContain("API key");
    verifyNoInteractions(builder);
  }

  @Test
  @DisplayName("Gemini lỗi → trả lỗi, giữ nguyên text người dùng, không lộ chuyện API key")
  void parseTransaction_geminiError_returnsError() {
    WebClient.Builder builder = fakeClient(null, new RuntimeException("INVALID_KEY"));

    AIParseResponse result = service(builder, "server-key").parseTransaction("ăn sáng 45k");

    assertThat(result.isSuccess()).isFalse();
    assertThat(result.getRawText()).isEqualTo("ăn sáng 45k");
    assertThat(result.getErrorMessage()).isNotBlank().doesNotContain("API key");
  }

  @Test
  @DisplayName("parse thành công với Gemini response hợp lệ")
  void parseTransaction_validResponse_returnsCorrectData() {
    String fakeGeminiResponse = """
        {
          "candidates": [{
            "content": {
              "parts": [{
                "text": "{\\"type\\":\\"EXPENSE\\",\\"amount\\":45000,\\"note\\":\\"ăn sáng\\",\\"suggestedCategory\\":\\"Ăn uống\\"}"
              }]
            }
          }]
        }
        """;

    AIParseResponse result = service(fakeClient(fakeGeminiResponse, null), "server-key")
        .parseTransaction("ăn sáng 45k");

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.getType()).isEqualTo("EXPENSE");
    assertThat(result.getAmount()).isEqualTo(45000L);
    assertThat(result.getNote()).isEqualTo("ăn sáng");
    assertThat(result.getSuggestedCategory()).isEqualTo("Ăn uống");
  }

  private static String geminiText(String json) {
    return """
        {"candidates":[{"content":{"parts":[{"text":%s}]}}]}
        """.formatted(new com.fasterxml.jackson.databind.node.TextNode(json).toString());
  }

  @Test
  @DisplayName("Hóa đơn: đọc được tổng tiền → giao dịch chi tiêu")
  void parseReceipt_valid() {
    String body = geminiText("{\"type\":\"EXPENSE\",\"amount\":254000,\"note\":\"Co.op\",\"suggestedCategory\":\"Mua sắm\"}");

    AIParseResponse r = service(fakeClient(body, null), "server-key").parseReceipt("aGVsbG8=", "image/jpeg");

    assertThat(r.isSuccess()).isTrue();
    assertThat(r.getAmount()).isEqualTo(254000L);
    assertThat(r.getNote()).isEqualTo("Co.op");
  }

  @Test
  @DisplayName("Hóa đơn: không đọc được tổng tiền (amount 0) → báo lỗi thân thiện")
  void parseReceipt_noTotal() {
    String body = geminiText("{\"type\":\"EXPENSE\",\"amount\":0,\"note\":\"\",\"suggestedCategory\":\"Khác\"}");

    AIParseResponse r = service(fakeClient(body, null), "server-key").parseReceipt("aGVsbG8=", "image/png");

    assertThat(r.isSuccess()).isFalse();
    assertThat(r.getErrorMessage()).contains("tổng tiền");
  }

  @Test
  @DisplayName("Hóa đơn: chưa cấu hình key → lỗi, không gọi Gemini")
  void parseReceipt_noKey() {
    WebClient.Builder builder = mock(WebClient.Builder.class);
    assertThat(service(builder, "").parseReceipt("aGVsbG8=", "image/png").isSuccess()).isFalse();
    verifyNoInteractions(builder);
  }

  private static String geminiBody(String text) throws Exception {
    return new ObjectMapper().writeValueAsString(java.util.Map.of("candidates", java.util.List.of(
        java.util.Map.of("content", java.util.Map.of("parts", java.util.List.of(java.util.Map.of("text", text)))))));
  }

  @Test
  @DisplayName("Đọc nhiều ảnh giá trong 1 lần gọi → mỗi ảnh 1 kết quả, ảnh lỗi được đánh dấu")
  void readPriceScreenshots_multipleImages() throws Exception {
    String json = "```json\n[{\"index\":0,\"name\":\"Nước giặt OMO 3.6kg\",\"price\":189000,\"originalPrice\":239000,"
        + "\"store\":\"Shopee\",\"url\":\"\",\"date\":\"2026-12-01\"},"
        + "{\"index\":1,\"name\":\"\",\"price\":0,\"originalPrice\":null,\"store\":\"\",\"url\":\"\",\"date\":null}]\n```";
    WebClient.Builder builder = fakeClient(geminiBody(json), null);

    var results = service(builder, "server-key").readPriceScreenshots(java.util.List.of(
        new GeminiService.ImageInput("AAAA", "image/png"), new GeminiService.ImageInput("BBBB", "image/jpeg"),
        new GeminiService.ImageInput("CCCC", "image/jpeg")));

    assertThat(results).hasSize(3);
    assertThat(results.get(0).success()).isTrue();
    assertThat(results.get(0).price()).isEqualTo(189000L);
    assertThat(results.get(0).originalPrice()).isEqualTo(239000L);
    assertThat(results.get(0).date()).isEqualTo(java.time.LocalDate.of(2026, 12, 1));
    assertThat(results.get(1).success()).isFalse();
    assertThat(results.get(2).success()).isFalse(); // AI bỏ sót ảnh → vẫn có kết quả lỗi
  }

  @Test
  @DisplayName("Đọc ảnh giá khi Gemini lỗi → mọi ảnh báo lỗi thân thiện")
  void readPriceScreenshots_error() {
    WebClient.Builder builder = fakeClient(null, new RuntimeException("RATE_LIMIT"));
    var results = service(builder, "server-key").readPriceScreenshots(java.util.List.of(
        new GeminiService.ImageInput("AAAA", "image/png")));
    assertThat(results).singleElement().satisfies(r -> {
      assertThat(r.success()).isFalse();
      assertThat(r.error()).contains("AI đang bận");
    });
  }

  @Test
  void modelUrl_usesConfiguredModel_andRejectsPathInjection() {
    assertThat(GeminiService.modelUrl("gemini-3.5-flash-lite"))
        .isEqualTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent");
    assertThat(GeminiService.modelUrl(" ")).contains("/gemini-2.5-flash:generateContent");
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> GeminiService.modelUrl("../../evil?x=1"))
        .isInstanceOf(IllegalStateException.class);
  }
}
