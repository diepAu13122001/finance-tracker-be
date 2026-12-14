package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.PriceRecord;
import com.diepau1312.financeTrackerBE.entity.PriceWatch;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PriceTrackerService — so sánh giá 3 tháng")
class PriceTrackerServiceTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
  private final PriceWatch watch = PriceWatch.builder().id(UUID.randomUUID()).name("Nước giặt OMO 3.6kg")
      .normalizedName("nuoc giat omo 3.6kg").targetPrice(180_000L).build();

  private PriceRecord rec(long price, int daysAgo, String store) {
    return PriceRecord.builder().id(UUID.randomUUID()).watch(watch).price(price)
        .observedAt(TODAY.minusDays(daysAgo)).store(store).source(PriceRecord.Source.MANUAL).build();
  }

  @Test
  @DisplayName("Giá mới nhất bằng thấp nhất 90 ngày → BEST; giá ngoài 90 ngày bị bỏ qua")
  void summarizeBest() {
    // mới → cũ; giá 150k cách đây 120 ngày không tính
    var s = PriceTrackerService.summarize(watch,
        List.of(rec(175_000, 1, "Tiki"), rec(189_000, 20, "Shopee"), rec(199_000, 60, "Lazada"), rec(150_000, 120, "Cũ")),
        TODAY, false);
    assertThat(s.getMin90()).isEqualTo(175_000L);
    assertThat(s.getMax90()).isEqualTo(199_000L);
    assertThat(s.getCount90()).isEqualTo(3);
    assertThat(s.getVerdict()).isEqualTo("BEST");
    assertThat(s.isTargetReached()).isTrue();
    assertThat(s.getTotalRecords()).isEqualTo(4);
  }

  @Test
  @DisplayName("Cao hơn mức thấp nhất > 5% → HIGH kèm % chênh")
  void checkHigh() {
    var res = PriceTrackerService.checkPrice(210_000, List.of(rec(175_000, 3, "Tiki"), rec(189_000, 10, "Shopee")));
    assertThat(res.getVerdict()).isEqualTo("HIGH");
    assertThat(res.getAboveMinPercent()).isEqualTo(20.0);
    assertThat(res.getMessage()).contains("175.000đ").contains("Tiki");
  }

  @Test
  @DisplayName("Trong 5% → GOOD; chưa có dữ liệu → NO_DATA")
  void checkGoodAndNoData() {
    assertThat(PriceTrackerService.checkPrice(180_000, List.of(rec(175_000, 3, null))).getVerdict()).isEqualTo("GOOD");
    assertThat(PriceTrackerService.checkPrice(180_000, List.of()).getVerdict()).isEqualTo("NO_DATA");
  }

  @Test
  @DisplayName("Ghép tên đọc từ ảnh với món đã theo dõi (bỏ dấu, chứa nhau)")
  void matchByName() {
    assertThat(PriceTrackerService.bestMatch("Nước giặt OMO 3.6kg túi", List.of(watch))).contains(watch);
    assertThat(PriceTrackerService.bestMatch("Bỉm Bobby size M", List.of(watch))).isEmpty();
  }

  @Test
  @DisplayName("Chỉ lưu link http(s)")
  void safeUrl() {
    assertThat(PriceTrackerService.safeUrl("https://shopee.vn/abc")).isEqualTo("https://shopee.vn/abc");
    assertThat(PriceTrackerService.safeUrl("javascript:alert(1)")).isNull();
  }
}
