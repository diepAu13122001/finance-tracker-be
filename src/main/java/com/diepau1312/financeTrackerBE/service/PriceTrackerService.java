package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.price.*;
import com.diepau1312.financeTrackerBE.entity.PriceRecord;
import com.diepau1312.financeTrackerBE.entity.PriceWatch;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.repository.PriceRecordRepository;
import com.diepau1312.financeTrackerBE.repository.PriceWatchRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import com.diepau1312.financeTrackerBE.util.VnTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Theo dõi giá trước khi mua (Premium, dùng chung trong gia đình).
 * Mục tiêu: biết giá đang thấy có phải rẻ nhất trong 3 tháng (90 ngày) gần nhất không.
 * Ảnh chụp màn hình chỉ được AI đọc 1 lần; mọi thống kê tính từ dữ liệu đã lưu.
 */
@Service
@RequiredArgsConstructor
public class PriceTrackerService {

  public static final int WINDOW_DAYS = 90;
  /** Giá ≤ min90 × 1,05 vẫn coi là "tốt" (gần mức thấp nhất) */
  static final double GOOD_TOLERANCE = 0.05;

  private final PriceWatchRepository watchRepo;
  private final PriceRecordRepository recordRepo;
  private final UserRepository userRepo;
  private final FamilyScope familyScope;
  private final GeminiService geminiService;
  private final AiQuotaService aiQuotaService;

  private User currentUser() {
    return userRepo.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user"));
  }

  // ─── Đọc ảnh (chưa lưu) ───────────────────────────────────────────────────

  public PriceScanResponse scan(PriceScanRequest request) {
    User me = currentUser();
    int n = request.getImages().size();
    aiQuotaService.consume(n);

    List<GeminiService.PriceReading> readings = geminiService.readPriceScreenshots(
        request.getImages().stream()
            .map(img -> new GeminiService.ImageInput(img.getImageBase64().replaceAll("\\s", ""), img.getMimeType()))
            .toList());

    long failed = readings.stream().filter(r -> !r.success()).count();
    if (failed > 0) aiQuotaService.refund((int) failed);

    List<PriceWatch> watches = watchRepo.findByUserIdInOrderByUpdatedAtDesc(familyScope.userIds(me.getId()));
    List<ScannedPrice> results = readings.stream().map(r -> {
      ScannedPrice.ScannedPriceBuilder b = ScannedPrice.builder()
          .index(r.index()).success(r.success()).name(r.name()).price(r.price())
          .originalPrice(r.originalPrice()).store(r.store()).url(r.url())
          .observedAt(r.date() != null && !r.date().isAfter(VnTime.today()) ? r.date() : VnTime.today())
          .errorMessage(r.error());
      if (r.success()) {
        bestMatch(r.name(), watches).ifPresent(w -> b.matchedWatchId(w.getId()).matchedWatchName(w.getName()));
      }
      return b.build();
    }).toList();
    return PriceScanResponse.builder().results(results).aiUnitsUsed((int) (n - failed)).build();
  }

  // ─── Lưu giá ──────────────────────────────────────────────────────────────

  @Transactional
  public List<PriceWatchResponse> saveRecords(List<PriceRecordRequest> requests) {
    User me = currentUser();
    List<UUID> scope = familyScope.userIds(me.getId());
    Map<String, PriceWatch> createdByName = new HashMap<>();
    Set<UUID> touched = new LinkedHashSet<>();

    for (PriceRecordRequest req : requests) {
      PriceWatch watch;
      if (req.getWatchId() != null) {
        watch = watchRepo.findByIdAndUserIdIn(req.getWatchId(), scope)
            .orElseThrow(() -> new NotFoundException("Không tìm thấy món đang theo dõi"));
      } else {
        String name = req.getNewWatchName() == null ? "" : req.getNewWatchName().trim();
        if (name.isEmpty()) throw new AuthException("Cần tên món hàng");
        String key = normalize(name);
        watch = createdByName.computeIfAbsent(key, k -> watchRepo.save(PriceWatch.builder()
            .user(me).name(name).normalizedName(k).build()));
      }
      LocalDate observed = req.getObservedAt() != null ? req.getObservedAt() : VnTime.today();
      if (observed.isAfter(VnTime.today())) observed = VnTime.today();
      recordRepo.save(PriceRecord.builder()
          .watch(watch).user(me).price(req.getPrice())
          .store(blankToNull(req.getStore())).url(safeUrl(req.getUrl()))
          .observedAt(observed)
          .source("SCREENSHOT".equalsIgnoreCase(req.getSource()) ? PriceRecord.Source.SCREENSHOT : PriceRecord.Source.MANUAL)
          .note(blankToNull(req.getNote()))
          .build());
      watch.setUpdatedAt(java.time.LocalDateTime.now());
      touched.add(watch.getId());
    }
    return touched.stream().map(id -> getWatch(id, false)).toList();
  }

  // ─── Xem ──────────────────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public List<PriceWatchResponse> list() {
    List<UUID> scope = familyScope.userIds(currentUser().getId());
    List<PriceWatch> watches = watchRepo.findByUserIdInOrderByUpdatedAtDesc(scope);
    if (watches.isEmpty()) return List.of();
    Map<UUID, List<PriceRecord>> byWatch = recordRepo.findByWatchIdInOrderByObservedAtDescCreatedAtDesc(
            watches.stream().map(PriceWatch::getId).toList())
        .stream().collect(Collectors.groupingBy(r -> r.getWatch().getId()));
    LocalDate today = VnTime.today();
    return watches.stream()
        .map(w -> summarize(w, byWatch.getOrDefault(w.getId(), List.of()), today, false))
        .toList();
  }

  @Transactional(readOnly = true)
  public PriceWatchResponse get(UUID id) {
    return getWatch(id, true);
  }

  private PriceWatchResponse getWatch(UUID id, boolean withRecords) {
    List<UUID> scope = familyScope.userIds(currentUser().getId());
    PriceWatch w = watchRepo.findByIdAndUserIdIn(id, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy món đang theo dõi"));
    return summarize(w, recordRepo.findByWatchIdOrderByObservedAtDescCreatedAtDesc(id), VnTime.today(), withRecords);
  }

  /** "Giá này có rẻ nhất 3 tháng không?" — chỉ tính, không lưu. */
  @Transactional(readOnly = true)
  public PriceCheckResponse check(UUID id, long price) {
    List<UUID> scope = familyScope.userIds(currentUser().getId());
    watchRepo.findByIdAndUserIdIn(id, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy món đang theo dõi"));
    List<PriceRecord> recent = within90(recordRepo.findByWatchIdOrderByObservedAtDescCreatedAtDesc(id), VnTime.today());
    return checkPrice(price, recent);
  }

  static PriceCheckResponse checkPrice(long price, List<PriceRecord> recent) {
    if (recent.isEmpty()) {
      return PriceCheckResponse.builder().price(price).verdict("NO_DATA")
          .message("Chưa có giá nào trong 3 tháng gần nhất để so sánh. Lưu giá này lại làm mốc nhé.").build();
    }
    PriceRecord min = recent.stream().min(Comparator.comparingLong(PriceRecord::getPrice)).orElseThrow();
    long avg = Math.round(recent.stream().mapToLong(PriceRecord::getPrice).average().orElse(0));
    String verdict = verdictOf(price, min.getPrice());
    double above = percentAbove(price, min.getPrice());
    String msg = switch (verdict) {
      case "BEST" -> "Đây là giá thấp nhất trong 3 tháng gần nhất — mua được!";
      case "GOOD" -> "Gần mức thấp nhất 3 tháng (chỉ cao hơn " + formatPercent(above) + ").";
      default -> "Cao hơn mức thấp nhất 3 tháng " + formatPercent(above) + " (" + formatVnd(min.getPrice())
          + (min.getStore() != null ? " ở " + min.getStore() : "") + "). Cân nhắc chờ thêm.";
    };
    return PriceCheckResponse.builder().price(price).min90(min.getPrice()).min90Store(min.getStore())
        .avg90(avg).verdict(verdict).aboveMinPercent(above).message(msg).build();
  }

  // ─── Sửa / xóa ────────────────────────────────────────────────────────────

  @Transactional
  public PriceWatchResponse createWatch(PriceWatchRequest req) {
    User me = currentUser();
    PriceWatch w = watchRepo.save(PriceWatch.builder()
        .user(me).name(req.getName().trim()).normalizedName(normalize(req.getName()))
        .unit(blankToNull(req.getUnit())).targetPrice(req.getTargetPrice()).notes(blankToNull(req.getNotes()))
        .build());
    return summarize(w, List.of(), VnTime.today(), true);
  }

  @Transactional
  public PriceWatchResponse updateWatch(UUID id, PriceWatchRequest req) {
    List<UUID> scope = familyScope.userIds(currentUser().getId());
    PriceWatch w = watchRepo.findByIdAndUserIdIn(id, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy món đang theo dõi"));
    w.setName(req.getName().trim());
    w.setNormalizedName(normalize(req.getName()));
    w.setUnit(blankToNull(req.getUnit()));
    w.setTargetPrice(req.getTargetPrice());
    w.setNotes(blankToNull(req.getNotes()));
    return summarize(w, recordRepo.findByWatchIdOrderByObservedAtDescCreatedAtDesc(id), VnTime.today(), true);
  }

  @Transactional
  public void deleteWatch(UUID id) {
    List<UUID> scope = familyScope.userIds(currentUser().getId());
    watchRepo.delete(watchRepo.findByIdAndUserIdIn(id, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy món đang theo dõi")));
  }

  @Transactional
  public void deleteRecord(UUID recordId) {
    List<UUID> scope = familyScope.userIds(currentUser().getId());
    recordRepo.delete(recordRepo.findByIdAndUserIdIn(recordId, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy mức giá")));
  }

  // ─── Thống kê ─────────────────────────────────────────────────────────────

  static List<PriceRecord> within90(List<PriceRecord> records, LocalDate today) {
    LocalDate from = today.minusDays(WINDOW_DAYS);
    return records.stream().filter(r -> !r.getObservedAt().isBefore(from)).toList();
  }

  static PriceWatchResponse summarize(PriceWatch w, List<PriceRecord> records, LocalDate today, boolean withRecords) {
    PriceWatchResponse.PriceWatchResponseBuilder b = PriceWatchResponse.builder()
        .id(w.getId()).name(w.getName()).unit(w.getUnit()).targetPrice(w.getTargetPrice()).notes(w.getNotes())
        .totalRecords(records.size());

    // records đã sắp mới → cũ
    PriceRecord latest = records.isEmpty() ? null : records.get(0);
    List<PriceRecord> recent = within90(records, today);
    if (latest != null) {
      b.latestPrice(latest.getPrice()).latestStore(latest.getStore()).latestObservedAt(latest.getObservedAt());
    }
    if (!recent.isEmpty()) {
      PriceRecord min = recent.stream().min(Comparator.comparingLong(PriceRecord::getPrice)).orElseThrow();
      long max = recent.stream().mapToLong(PriceRecord::getPrice).max().orElse(0);
      long avg = Math.round(recent.stream().mapToLong(PriceRecord::getPrice).average().orElse(0));
      b.min90(min.getPrice()).min90Store(min.getStore()).min90At(min.getObservedAt())
          .max90(max).avg90(avg).count90(recent.size());
      if (latest != null && !latest.getObservedAt().isBefore(today.minusDays(WINDOW_DAYS))) {
        b.verdict(verdictOf(latest.getPrice(), min.getPrice()))
            .aboveMinPercent(percentAbove(latest.getPrice(), min.getPrice()));
      } else {
        b.verdict("NO_DATA");
      }
    } else {
      b.verdict("NO_DATA");
    }
    b.targetReached(latest != null && w.getTargetPrice() != null && latest.getPrice() <= w.getTargetPrice());
    if (withRecords) {
      b.records(records.stream().map(PriceTrackerService::toRecordResponse).toList());
    }
    return b.build();
  }

  static String verdictOf(long price, long min90) {
    if (price <= min90) return "BEST";
    if (price <= Math.round(min90 * (1 + GOOD_TOLERANCE))) return "GOOD";
    return "HIGH";
  }

  static double percentAbove(long price, long min) {
    if (min <= 0 || price <= min) return 0.0;
    return Math.round((price - min) * 1000.0 / min) / 10.0;
  }

  private static PriceRecordResponse toRecordResponse(PriceRecord r) {
    return PriceRecordResponse.builder()
        .id(r.getId()).watchId(r.getWatch().getId()).price(r.getPrice()).store(r.getStore()).url(r.getUrl())
        .observedAt(r.getObservedAt()).source(r.getSource().name()).note(r.getNote())
        .addedBy(r.getUser() != null ? FamilyService.displayName(r.getUser()) : null)
        .build();
  }

  // ─── Ghép tên ảnh mới với món đã có ──────────────────────────────────────

  static Optional<PriceWatch> bestMatch(String name, List<PriceWatch> watches) {
    String n = normalize(name);
    if (n.isEmpty()) return Optional.empty();
    PriceWatch best = null;
    double bestScore = 0;
    for (PriceWatch w : watches) {
      double score = similarity(n, w.getNormalizedName());
      if (score > bestScore) {
        bestScore = score;
        best = w;
      }
    }
    return bestScore >= 0.6 ? Optional.ofNullable(best) : Optional.empty();
  }

  /** Độ giống nhau theo từ (Jaccard); chứa trọn tên kia → 0.9 */
  static double similarity(String a, String b) {
    if (a.equals(b)) return 1.0;
    if (a.isEmpty() || b.isEmpty()) return 0;
    if (a.contains(b) || b.contains(a)) return 0.9;
    Set<String> ta = new HashSet<>(Arrays.asList(a.split(" ")));
    Set<String> tb = new HashSet<>(Arrays.asList(b.split(" ")));
    Set<String> inter = new HashSet<>(ta);
    inter.retainAll(tb);
    Set<String> union = new HashSet<>(ta);
    union.addAll(tb);
    return union.isEmpty() ? 0 : (double) inter.size() / union.size();
  }

  static String normalize(String s) {
    return HouseholdService.normalize(s).replaceAll("[^a-z0-9 .,]", " ").replaceAll("\\s+", " ").trim();
  }

  private static String blankToNull(String v) {
    return v == null || v.isBlank() ? null : v.trim();
  }

  /** Chỉ nhận link http(s) — tránh lưu javascript: hay data: để hiển thị lại. */
  static String safeUrl(String url) {
    if (url == null || url.isBlank()) return null;
    String u = url.trim();
    return u.matches("(?i)^https?://.+") ? u : null;
  }

  private static String formatPercent(double p) {
    return (p == Math.floor(p) ? String.valueOf((long) p) : String.valueOf(p)).replace('.', ',') + "%";
  }

  private static String formatVnd(long v) {
    return String.format(Locale.ROOT, "%,d", v).replace(',', '.') + "đ";
  }
}
