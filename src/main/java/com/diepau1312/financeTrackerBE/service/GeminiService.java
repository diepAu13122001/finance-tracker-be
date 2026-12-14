package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.ai.AIClassifyResponse;
import com.diepau1312.financeTrackerBE.dto.ai.AIParseResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class GeminiService {

  private static final String GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta/models/";

  private static final String NOT_CONFIGURED = "NOT_CONFIGURED";

  private final WebClient.Builder webClientBuilder;
  private final ObjectMapper objectMapper;

  /** Key Gemini của hệ thống — từ biến môi trường GEMINI_API_KEY, không bao giờ trả về client. */
  @Value("${app.gemini.api-key:}")
  private String apiKey;

  /**
   * Model Gemini (biến môi trường GEMINI_MODEL). gemini-2.5-flash đã ngừng từ 01/12/2026 và được Google
   * tự chuyển sang gemini-3.5-flash-lite — đổi model bằng biến môi trường, không cần sửa code.
   */
  @Value("${app.gemini.model:gemini-2.5-flash}")
  private String model;

  /** Chỉ chấp nhận tên model hợp lệ để không chèn được đường dẫn lạ vào URL */
  static String modelUrl(String model) {
    String m = (model == null || model.isBlank()) ? "gemini-2.5-flash" : model.trim();
    if (!m.matches("[a-z0-9.\\-]{3,64}")) throw new IllegalStateException("GEMINI_MODEL không hợp lệ");
    return GEMINI_BASE + m + ":generateContent";
  }

  /** Gọi Gemini; key gửi qua header (không nằm trong URL nên không lọt vào log). */
  private String callGemini(Map<String, Object> requestBody) {
    if (apiKey == null || apiKey.isBlank()) {
      throw new RuntimeException(NOT_CONFIGURED);
    }
    return webClientBuilder.build().post().uri(modelUrl(model))
        .headers(h -> h.set("x-goog-api-key", apiKey))
        .bodyValue(requestBody)
        .retrieve()
        .onStatus(status -> status.value() == 429, r -> Mono.error(new RuntimeException("RATE_LIMIT")))
        .onStatus(status -> status.value() == 400, r -> Mono.error(new RuntimeException("BAD_REQUEST")))
        .onStatus(status -> status.value() == 403, r -> Mono.error(new RuntimeException("INVALID_KEY")))
        .bodyToMono(String.class).block();
  }

  /** Câu báo lỗi cho người dùng — không nhắc tới API key (người dùng không quản lý key). */
  private static String userMessage(RuntimeException e) {
    String code = e.getMessage() == null ? "" : e.getMessage();
    return switch (code) {
      case "RATE_LIMIT" -> "AI đang bận, thử lại sau ít phút.";
      case "BAD_REQUEST" -> "AI không xử lý được nội dung này, thử viết lại.";
      default -> "AI tạm thời chưa sẵn sàng, thử lại sau.";
    };
  }

  public AIParseResponse parseTransaction(String text) {
    String prompt = buildPrompt(text);

    Map<String, Object> requestBody = Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))));

    try {
      var response = callGemini(requestBody);

      return parseGeminiResponse(response, text);

    } catch (RuntimeException e) {
      // Không log nội dung người dùng nhập (có thể chứa thông tin cá nhân)
      log.warn("Gemini API error [{}]", e.getMessage());
      return AIParseResponse.builder().success(false).rawText(text).errorMessage(userMessage(e)).build();
    }
  }

  /**
   * Đọc ảnh hóa đơn → 1 giao dịch chi tiêu (tổng tiền, tên cửa hàng, danh mục gợi ý).
   * Ảnh chỉ gửi tới Gemini, không lưu lại và không ghi log.
   */
  public AIParseResponse parseReceipt(String imageBase64, String mimeType) {
    String prompt = """
        Đây là ảnh hóa đơn / biên lai mua hàng ở Việt Nam. Trả về JSON thuần (không có ```json, không giải thích):
        {"type":"EXPENSE","amount":254000,"note":"Siêu thị Co.op","suggestedCategory":"Mua sắm"}

        Quy tắc:
        - amount: TỔNG số tiền phải trả (sau giảm giá, gồm VAT), số nguyên VND
        - note: tên cửa hàng hoặc mô tả ngắn gọn bằng tiếng Việt
        - suggestedCategory: một trong [Ăn uống, Di chuyển, Mua sắm, Giải trí, Sức khỏe, Giáo dục, Lương, Đầu tư, Khác]
        - Nếu không phải hóa đơn hoặc không đọc được tổng tiền: {"type":"EXPENSE","amount":0,"note":"","suggestedCategory":"Khác"}
        """;

    Map<String, Object> requestBody = Map.of("contents", List.of(Map.of("parts", List.of(
        Map.of("inline_data", Map.of("mime_type", mimeType, "data", imageBase64)),
        Map.of("text", prompt)))));

    try {
      AIParseResponse parsed = parseGeminiResponse(callGemini(requestBody), "");
      if (parsed.isSuccess() && (parsed.getAmount() == null || parsed.getAmount() <= 0)) {
        return AIParseResponse.builder().success(false).rawText("")
            .errorMessage("Không đọc được tổng tiền trên hóa đơn, thử chụp rõ hơn.").build();
      }
      return parsed;
    } catch (RuntimeException e) {
      log.warn("Gemini receipt error [{}]", e.getMessage());
      return AIParseResponse.builder().success(false).rawText("").errorMessage(userMessage(e)).build();
    }
  }

  /** Ảnh đầu vào cho AI (base64 không có tiền tố data:). */
  public record ImageInput(String base64, String mimeType) {
  }

  /** Kết quả đọc 1 ảnh chụp màn hình giá. */
  public record PriceReading(int index, boolean success, String name, Long price, Long originalPrice,
                             String store, String url, java.time.LocalDate date, String error) {
  }

  /**
   * Đọc NHIỀU ảnh chụp màn hình sản phẩm (Shopee, Lazada, Tiki, web siêu thị...) trong MỘT lần gọi
   * → tên món, giá đang bán, nơi bán. Ảnh không được lưu/ghi log; kết quả lưu thành dữ liệu
   * nên xem lại sau này không tốn thêm lượt AI.
   */
  public List<PriceReading> readPriceScreenshots(List<ImageInput> images) {
    List<Map<String, Object>> parts = new java.util.ArrayList<>();
    for (int i = 0; i < images.size(); i++) {
      parts.add(Map.of("text", "Ảnh số " + i + ":"));
      parts.add(Map.of("inline_data", Map.of("mime_type", images.get(i).mimeType(), "data", images.get(i).base64())));
    }
    parts.add(Map.of("text", """
        Mỗi ảnh trên là ảnh chụp màn hình một sản phẩm đang bán (sàn TMĐT, web cửa hàng, ảnh kệ hàng có bảng giá) ở Việt Nam.
        Trả về JSON thuần là MẢNG, mỗi ảnh đúng 1 phần tử, theo thứ tự ảnh (không có ```json, không giải thích):
        [{"index":0,"name":"Nước giặt OMO Matic 3.6kg","price":189000,"originalPrice":239000,"store":"Shopee - OMO Official","url":"","date":null}]

        Quy tắc:
        - name: tên sản phẩm ngắn gọn, giữ thương hiệu + dung tích/khối lượng (bỏ chữ quảng cáo)
        - price: giá đang bán thực tế sau giảm (số nguyên VND); nếu là khoảng giá thì lấy giá thấp nhất
        - originalPrice: giá gốc bị gạch nếu có, không có thì null
        - store: tên sàn/cửa hàng nếu thấy, không thấy thì ""
        - url: đường link nếu hiện trong ảnh, không thấy thì ""
        - date: ngày hiển thị trong ảnh dạng YYYY-MM-DD nếu có, không có thì null
        - Ảnh có nhiều sản phẩm: lấy sản phẩm chính (to nhất / ở giữa)
        - Không đọc được giá: {"index":i,"name":"","price":0,"originalPrice":null,"store":"","url":"","date":null}
        """));

    Map<String, Object> requestBody = Map.of("contents", List.of(Map.of("parts", parts)));
    try {
      return parsePriceReadings(callGemini(requestBody), images.size());
    } catch (RuntimeException e) {
      log.warn("Gemini price scan error [{}]", e.getMessage());
      String msg = userMessage(e);
      return java.util.stream.IntStream.range(0, images.size())
          .mapToObj(i -> new PriceReading(i, false, null, null, null, null, null, null, msg))
          .toList();
    }
  }

  List<PriceReading> parsePriceReadings(String responseJson, int count) {
    PriceReading[] out = new PriceReading[count];
    try {
      JsonNode root = objectMapper.readTree(responseJson);
      String content = root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();
      JsonNode arr = objectMapper.readTree(stripMarkdownJson(content));
      if (arr.isObject()) {
        arr = objectMapper.createArrayNode().add(arr);
      }
      for (int pos = 0; pos < arr.size(); pos++) {
        JsonNode n = arr.get(pos);
        int idx = n.path("index").asInt(pos);
        if (idx < 0 || idx >= count || out[idx] != null) idx = pos;
        if (idx >= count) break;
        String name = n.path("name").asText("").trim();
        long price = n.path("price").asLong(0);
        Long original = n.path("originalPrice").isNumber() ? n.path("originalPrice").asLong() : null;
        java.time.LocalDate date = null;
        String d = n.path("date").asText("");
        if (d.matches("\\d{4}-\\d{2}-\\d{2}")) {
          try {
            date = java.time.LocalDate.parse(d);
          } catch (Exception ignored) {
            // ngày sai định dạng → bỏ qua
          }
        }
        boolean ok = price > 0 && !name.isEmpty();
        out[idx] = new PriceReading(idx, ok, name, ok ? price : null,
            original != null && original > price ? original : null,
            n.path("store").asText("").trim(), n.path("url").asText("").trim(), date,
            ok ? null : "Không đọc được tên hoặc giá trong ảnh này, thử chụp rõ phần giá.");
      }
    } catch (Exception e) {
      log.warn("Failed to parse price scan response: {}", e.getMessage());
    }
    for (int i = 0; i < count; i++) {
      if (out[i] == null) {
        out[i] = new PriceReading(i, false, null, null, null, null, null, null, "Không thể phân tích kết quả từ AI");
      }
    }
    return List.of(out);
  }

  private String buildPrompt(String text) {
    return """
        Phân tích đoạn văn tiếng Việt sau và trả về JSON thuần (không có ```json, không giải thích):

        Text: "%s"

        Trả về JSON với format CHÍNH XÁC này:
        {"type":"EXPENSE","amount":45000,"note":"ăn trưa","suggestedCategory":"Ăn uống"}

        Quy tắc:
        - type: "INCOME" nếu là thu nhập (lương, thưởng, bán hàng), còn lại là "EXPENSE"
        - amount: số nguyên VND (45k=45000, 1.5tr=1500000, 2m=2000000)
        - note: tóm tắt ngắn gọn bằng tiếng Việt
        - suggestedCategory: một trong [Ăn uống, Di chuyển, Mua sắm, Giải trí, Sức khỏe, Giáo dục, Lương, Đầu tư, Khác]
        """.formatted(text);
  }

  /**
   * Strip markdown code block mà Gemini đôi khi trả về dù đã dặn không dùng.
   * Ví dụ Gemini trả: ```json\n{"type":"EXPENSE"}\n```
   * Sau khi strip còn: {"type":"EXPENSE"}
   */
  private String stripMarkdownJson(String raw) {
    if (raw == null)
      return "";
    String trimmed = raw.trim();
    // Xóa ```json hoặc ``` ở đầu
    if (trimmed.startsWith("```")) {
      int firstNewline = trimmed.indexOf('\n');
      if (firstNewline != -1) {
        trimmed = trimmed.substring(firstNewline + 1);
      }
    }
    // Xóa ``` ở cuối
    if (trimmed.endsWith("```")) {
      trimmed = trimmed.substring(0, trimmed.lastIndexOf("```"));
    }
    return trimmed.trim();
  }

  private AIParseResponse parseGeminiResponse(String responseJson, String originalText) {
    try {
      JsonNode root = objectMapper.readTree(responseJson);
      String content = root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();

      // Strip markdown trước khi parse JSON
      String cleanContent = stripMarkdownJson(content);

      JsonNode result = objectMapper.readTree(cleanContent);

      return AIParseResponse.builder().success(true).rawText(originalText).type(result.path("type").asText("EXPENSE"))
          .amount(result.path("amount").asLong(0)).note(result.path("note").asText(""))
          .suggestedCategory(result.path("suggestedCategory").asText()).build();

    } catch (Exception e) {
      log.warn("Failed to parse Gemini response: {}", e.getMessage());
      return AIParseResponse.builder().success(false).rawText(originalText)
          .errorMessage("Không thể phân tích kết quả từ AI").build();
    }
  }

  public AIClassifyResponse classifyHouseholdItem(String name, String brand) {
    String prompt = buildClassifyPrompt(name, brand);

    Map<String, Object> requestBody = Map.of(
        "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))));

    try {
      var response = callGemini(requestBody);

      return parseClassifyResponse(response, name);

    } catch (RuntimeException e) {
      log.warn("Gemini API error [{}]", e.getMessage());
      return AIClassifyResponse.builder()
          .success(false).errorMessage(userMessage(e)).build();
    }
  }

  private String buildClassifyPrompt(String name, String brand) {
    String input = brand != null && !brand.isBlank()
        ? name + " (" + brand + ")"
        : name;

    return """
        Phân loại sản phẩm gia đình này vào đúng 1 category. Trả về JSON thuần (không có ```json, không giải thích):

        Sản phẩm: "%s"

        {"category":"SKINCARE","subcategory":"Skincare - Dưỡng ẩm","reasoning":"Là kem dưỡng da"}

        Quy tắc category:
        - SKINCARE:  mỹ phẩm, chăm sóc da mặt, tóc, cơ thể
        - HOUSECARE: chất tẩy rửa, lau nhà, vệ sinh phòng tắm
        - FOOD:      thực phẩm, đồ uống, gia vị
        - CLOTHES:   quần áo, giày dép, phụ kiện
        - OTHER:     không thuộc 4 loại trên

        Chỉ dùng đúng 5 category trên. Không giải thích thêm ngoài JSON.
        """.formatted(input);
  }

  private AIClassifyResponse parseClassifyResponse(String responseJson, String originalName) {
    try {
      JsonNode root = objectMapper.readTree(responseJson);
      String content = root.path("candidates").get(0)
          .path("content").path("parts").get(0)
          .path("text").asText();

      log.info("Gemini raw content for '{}': [{}]", originalName, content);
      // Strip markdown trước khi parse JSON
      String cleanContent = stripMarkdownJson(content);
      log.info("After strip: [{}]", cleanContent); // thêm dòng này

      JsonNode result = objectMapper.readTree(cleanContent);

      return AIClassifyResponse.builder()
          .success(true)
          .category(result.path("category").asText("OTHER"))
          .subcategory(result.path("subcategory").asText(""))
          .reasoning(result.path("reasoning").asText(""))
          .build();

    } catch (Exception e) {
      log.warn("Failed to parse classify response for '{}': {}", originalName, e.getMessage());
      return AIClassifyResponse.builder()
          .success(false)
          .errorMessage("Không thể phân tích kết quả từ AI")
          .build();
    }
  }
}