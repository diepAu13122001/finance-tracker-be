package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.household.*;
import com.diepau1312.financeTrackerBE.dto.transaction.TransactionRequest;
import com.diepau1312.financeTrackerBE.entity.*;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemCategory;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemStatus;
import com.diepau1312.financeTrackerBE.entity.Transaction.TransactionType;
import com.diepau1312.financeTrackerBE.entity.Wallet.WalletStatus;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.repository.*;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import com.diepau1312.financeTrackerBE.util.VnTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Đồ dùng gia đình (Premium). Dữ liệu dùng chung trong gia đình: mọi thao tác
 * tìm món đều theo phạm vi FamilyScope (chính mình + thành viên cùng nhà).
 */
@Service
@RequiredArgsConstructor
public class HouseholdService {

  /** Lọc theo hạn dùng */
  public enum ExpiryWindow { ALL, EXPIRED, D7, D30, D90, NO_EXPIRY }

  /** Thứ tự sắp xếp danh sách */
  public enum SortBy { SMART, EXPIRY, NEWEST, NAME, PRICE_DESC, PURCHASE_DESC }

  /** Giá trị groupId đặc biệt: món chưa phân nhóm */
  public static final String UNGROUPED = "NONE";

  private final HouseholdItemRepository householdRepo;
  private final ItemReviewRepository reviewRepo;
  private final UserRepository userRepo;
  private final CategoryRepository categoryRepository;
  private final WalletRepository walletRepository;
  private final TransactionService transactionService;
  private final HouseholdGroupRepository groupRepo;
  private final FamilyScope familyScope;
  private final NotificationService notificationService;

  private User getCurrentUser() {
    return userRepo.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user"));
  }

  private HouseholdItem findInScope(UUID id, List<UUID> scope) {
    return householdRepo.findByIdAndUserIdIn(id, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy mặt hàng"));
  }

  // ─── Danh sách ─────────────────────────────────────────────────────────────

  /** Giữ chữ ký cũ cho code/test cũ. */
  @Transactional(readOnly = true)
  public Page<HouseholdItemResponse> getAll(int page, int size, ItemStatus status, ItemCategory category) {
    return search(page, size, status, category, null, ExpiryWindow.ALL, SortBy.NEWEST, null);
  }

  /**
   * Danh sách có lọc + sắp xếp. Dữ liệu một hộ gia đình nhỏ (vài trăm món) nên lọc/sắp xếp
   * trong bộ nhớ: đơn giản, kiểm soát được "null đứng cuối" và thứ tự "cần chú ý".
   */
  @Transactional(readOnly = true)
  public Page<HouseholdItemResponse> search(int page, int size, ItemStatus status, ItemCategory category,
                                            String groupId, ExpiryWindow expiry, SortBy sort, String query) {
    User me = getCurrentUser();
    List<UUID> scope = familyScope.userIds(me.getId());
    LocalDate today = VnTime.today();
    String q = normalize(query);

    List<HouseholdItem> filtered = householdRepo.findAllInScope(scope).stream()
        .filter(h -> status == null || h.getStatus() == status)
        .filter(h -> category == null || h.getCategory() == category)
        .filter(h -> matchesGroup(h, groupId))
        .filter(h -> matchesExpiry(h, expiry == null ? ExpiryWindow.ALL : expiry, today))
        .filter(h -> q.isEmpty() || normalize(h.getName() + " " + Objects.toString(h.getBrand(), "")).contains(q))
        .sorted(comparator(sort == null ? SortBy.SMART : sort, today))
        .toList();

    int safeSize = Math.min(Math.max(size, 1), 500);
    int from = Math.min(page * safeSize, filtered.size());
    int to = Math.min(from + safeSize, filtered.size());
    Map<UUID, ItemReview> myReviews = myReviewsByItem(me.getId(), filtered.subList(from, to));

    List<HouseholdItemResponse> content = filtered.subList(from, to).stream()
        .map(h -> toResponse(h, me.getId(), myReviews.get(h.getId())))
        .toList();
    return new PageImpl<>(content, PageRequest.of(page, safeSize), filtered.size());
  }

  private static boolean matchesGroup(HouseholdItem h, String groupId) {
    if (groupId == null || groupId.isBlank()) return true;
    if (UNGROUPED.equalsIgnoreCase(groupId)) return h.getGroup() == null;
    return h.getGroup() != null && h.getGroup().getId().toString().equals(groupId);
  }

  static boolean matchesExpiry(HouseholdItem h, ExpiryWindow w, LocalDate today) {
    LocalDate exp = h.getExpiryDate();
    return switch (w) {
      case ALL -> true;
      case NO_EXPIRY -> exp == null;
      case EXPIRED -> exp != null && exp.isBefore(today) && h.getStatus() != ItemStatus.FINISHED;
      case D7, D30, D90 -> {
        if (exp == null || exp.isBefore(today) || h.getStatus() == ItemStatus.FINISHED) yield false;
        int days = w == ExpiryWindow.D7 ? 7 : w == ExpiryWindow.D30 ? 30 : 90;
        yield !exp.isAfter(today.plusDays(days));
      }
    };
  }

  /** Mức ưu tiên "cần chú ý": quá hạn → sắp hết hạn → cần mua thêm → đang dùng → đã hết. */
  static int attentionRank(HouseholdItem h, LocalDate today) {
    if (h.getStatus() == ItemStatus.FINISHED) return 4;
    LocalDate exp = h.getExpiryDate();
    if (exp != null && exp.isBefore(today)) return 0;
    int notify = h.getNotifyBeforeDays() != null ? h.getNotifyBeforeDays() : 7;
    if (exp != null && !exp.isAfter(today.plusDays(notify))) return 1;
    if (h.getStatus() == ItemStatus.NEED_RESTOCK) return 2;
    return 3;
  }

  static Comparator<HouseholdItem> comparator(SortBy sort, LocalDate today) {
    Comparator<HouseholdItem> byExpiry = Comparator.comparing(HouseholdItem::getExpiryDate,
        Comparator.nullsLast(Comparator.naturalOrder()));
    Comparator<HouseholdItem> byName = Comparator.comparing(h -> normalize(h.getName()));
    Comparator<HouseholdItem> byCreatedDesc = Comparator.comparing(HouseholdItem::getCreatedAt,
        Comparator.nullsLast(Comparator.reverseOrder()));
    return switch (sort) {
      case SMART -> Comparator.<HouseholdItem>comparingInt(h -> attentionRank(h, today))
          .thenComparing(byExpiry).thenComparing(byName);
      case EXPIRY -> byExpiry.thenComparing(byName);
      case NEWEST -> byCreatedDesc.thenComparing(byName);
      case NAME -> byName;
      case PRICE_DESC -> Comparator.comparing(HouseholdItem::getPrice,
          Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(byName);
      case PURCHASE_DESC -> Comparator.comparing(HouseholdItem::getPurchaseDate,
          Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(byName);
    };
  }

  static String normalize(String s) {
    if (s == null) return "";
    String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT).trim(), Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "").replace('đ', 'd');
    return n.replaceAll("\\s+", " ");
  }

  @Transactional(readOnly = true)
  public HouseholdItemResponse getById(UUID id) {
    User me = getCurrentUser();
    HouseholdItem item = findInScope(id, familyScope.userIds(me.getId()));
    return toResponse(item, me.getId(), reviewRepo.findByItemIdAndUserId(id, me.getId()).orElse(null));
  }

  // ─── Thêm / sửa / xóa ──────────────────────────────────────────────────────

  @Transactional
  public HouseholdItemResponse create(HouseholdItemRequest request) {
    User user = getCurrentUser();
    List<UUID> scope = familyScope.userIds(user.getId());
    HouseholdItem item = HouseholdItem.builder()
        .user(user)
        .name(request.getName().trim())
        .brand(blankToNull(request.getBrand()))
        .category(request.getCategory() != null ? request.getCategory() : ItemCategory.OTHER)
        .group(resolveGroup(request.getGroupId(), scope))
        .price(request.getPrice())
        .purchaseDate(request.getPurchaseDate())
        .expiryDate(request.getExpiryDate())
        .quantity(request.getQuantity())
        .unit(blankToNull(request.getUnit()))
        .notifyBeforeDays(request.getNotifyBeforeDays() != null ? request.getNotifyBeforeDays() : 7)
        .notes(blankToNull(request.getNotes()))
        .build();

    HouseholdItem saved = householdRepo.save(item);

    if (request.isLinkToTransaction() && request.getPrice() != null && request.getPrice() > 0) {
      createLinkedExpense(user.getId(), request);
    }

    return toResponse(saved, user.getId(), null);
  }

  @Transactional
  public HouseholdItemResponse update(UUID id, HouseholdItemRequest request) {
    User me = getCurrentUser();
    List<UUID> scope = familyScope.userIds(me.getId());
    HouseholdItem item = findInScope(id, scope);

    item.setName(request.getName().trim());
    item.setBrand(blankToNull(request.getBrand()));
    if (request.getCategory() != null) {
      item.setCategory(request.getCategory());
    }
    item.setGroup(resolveGroup(request.getGroupId(), scope));
    item.setPrice(request.getPrice());
    item.setPurchaseDate(request.getPurchaseDate());
    item.setExpiryDate(request.getExpiryDate());
    item.setQuantity(request.getQuantity());
    item.setUnit(blankToNull(request.getUnit()));
    if (request.getNotifyBeforeDays() != null) {
      item.setNotifyBeforeDays(request.getNotifyBeforeDays());
    }
    item.setNotes(blankToNull(request.getNotes()));
    HouseholdItem saved = householdRepo.save(item);
    return toResponse(saved, me.getId(), reviewRepo.findByItemIdAndUserId(id, me.getId()).orElse(null));
  }

  @Transactional
  public HouseholdItemResponse updateStatus(UUID id, ItemStatus newStatus) {
    User me = getCurrentUser();
    List<UUID> scope = familyScope.userIds(me.getId());
    HouseholdItem item = findInScope(id, scope);
    ItemStatus old = item.getStatus();
    item.setStatus(newStatus);
    HouseholdItem saved = householdRepo.save(item);

    // Báo cho người khác trong nhà biết cần mua thêm
    if (newStatus == ItemStatus.NEED_RESTOCK && old != ItemStatus.NEED_RESTOCK && scope.size() > 1) {
      String who = FamilyService.displayName(me);
      for (UUID uid : scope) {
        if (uid.equals(me.getId())) continue;
        userRepo.findById(uid).ifPresent(u -> notificationService.notify(u, "ITEM_RESTOCK",
            "Cần mua thêm: " + item.getName(),
            who + " vừa đánh dấu \"" + item.getName() + "\" cần mua thêm.",
            item.getId(), "/household/" + item.getId(), null));
      }
    }
    return toResponse(saved, me.getId(), reviewRepo.findByItemIdAndUserId(id, me.getId()).orElse(null));
  }

  @Transactional
  public void delete(UUID id) {
    User me = getCurrentUser();
    householdRepo.delete(findInScope(id, familyScope.userIds(me.getId())));
  }

  // ─── Đánh giá (xem lại + sửa được) ─────────────────────────────────────────

  /** Thêm hoặc sửa đánh giá của tôi cho món này (mỗi người 1 đánh giá / món). */
  @Transactional
  public ReviewResponse addReview(UUID itemId, ReviewRequest request) {
    User user = getCurrentUser();
    HouseholdItem item = findInScope(itemId, familyScope.userIds(user.getId()));

    ItemReview review = reviewRepo.findByItemIdAndUserId(itemId, user.getId())
        .orElse(ItemReview.builder().item(item).user(user).build());

    review.setRating(request.getRating());
    review.setReviewText(blankToNull(request.getReviewText()));
    review.setWouldBuyAgain(request.getWouldBuyAgain());
    ItemReview saved = reviewRepo.save(review);
    return ReviewResponse.from(saved, user.getId(), FamilyService.displayName(user));
  }

  /** Mọi đánh giá cho món này trong gia đình (của tôi đứng đầu). */
  @Transactional(readOnly = true)
  public List<ReviewResponse> getReviews(UUID itemId) {
    User me = getCurrentUser();
    findInScope(itemId, familyScope.userIds(me.getId()));
    return reviewRepo.findByItemIdOrderByReviewedAtDesc(itemId).stream()
        .map(r -> ReviewResponse.from(r, me.getId(), FamilyService.displayName(r.getUser())))
        .sorted(Comparator.comparing(ReviewResponse::isMine).reversed())
        .toList();
  }

  @Transactional
  public void deleteReview(UUID itemId) {
    User me = getCurrentUser();
    findInScope(itemId, familyScope.userIds(me.getId()));
    ItemReview review = reviewRepo.findByItemIdAndUserId(itemId, me.getId())
        .orElseThrow(() -> new NotFoundException("Bạn chưa đánh giá món này"));
    reviewRepo.delete(review);
  }

  @Transactional
  public HouseholdItemResponse saveAiCategory(UUID itemId, String aiCategory) {
    User me = getCurrentUser();
    HouseholdItem item = findInScope(itemId, familyScope.userIds(me.getId()));
    item.setAiCategory(aiCategory);
    return toResponse(householdRepo.save(item), me.getId(), null);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> getTopRated(String category, int limit) {
    UUID userId = getCurrentUser().getId();
    List<Object[]> rows = reviewRepo.findTopRatedItems(familyScope.userIds(userId), category,
        Math.min(Math.max(limit, 1), 50));

    return rows.stream().map(r -> {
      Map<String, Object> map = new LinkedHashMap<>();
      map.put("itemId", r[0]);
      map.put("name", r[1]);
      map.put("brand", r[2]);
      map.put("category", r[3]);
      map.put("avgRating", r[4]);
      map.put("reviewCount", r[5]);
      map.put("wouldBuyPct", r[7]);
      return map;
    }).toList();
  }

  // ─── Nhóm tùy chỉnh ───────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public List<HouseholdGroupResponse> getGroups() {
    List<UUID> scope = familyScope.userIds(getCurrentUser().getId());
    Map<UUID, Long> counts = householdRepo.findAllInScope(scope).stream()
        .filter(h -> h.getGroup() != null)
        .collect(Collectors.groupingBy(h -> h.getGroup().getId(), Collectors.counting()));
    return groupRepo.findByUserIdInOrderBySortOrderAscNameAsc(scope).stream()
        .map(g -> toGroupResponse(g, counts.getOrDefault(g.getId(), 0L)))
        .toList();
  }

  @Transactional
  public HouseholdGroupResponse createGroup(HouseholdGroupRequest req) {
    User me = getCurrentUser();
    List<UUID> scope = familyScope.userIds(me.getId());
    if (groupRepo.countByUserIdIn(scope) >= 50) {
      throw new AuthException("Tối đa 50 nhóm");
    }
    int nextOrder = groupRepo.findByUserIdInOrderBySortOrderAscNameAsc(scope).stream()
        .mapToInt(HouseholdGroup::getSortOrder).max().orElse(-1) + 1;
    HouseholdGroup g = groupRepo.save(HouseholdGroup.builder()
        .user(me).name(req.getName().trim())
        .color(req.getColor() != null ? req.getColor() : "#6b7280")
        .sortOrder(nextOrder).build());
    return toGroupResponse(g, 0);
  }

  @Transactional
  public HouseholdGroupResponse updateGroup(UUID id, HouseholdGroupRequest req) {
    List<UUID> scope = familyScope.userIds(getCurrentUser().getId());
    HouseholdGroup g = groupRepo.findByIdAndUserIdIn(id, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy nhóm"));
    g.setName(req.getName().trim());
    if (req.getColor() != null) g.setColor(req.getColor());
    return toGroupResponse(g, 0);
  }

  /** Xóa nhóm: các món trong nhóm chuyển về "Chưa phân nhóm" (ON DELETE SET NULL). */
  @Transactional
  public void deleteGroup(UUID id) {
    List<UUID> scope = familyScope.userIds(getCurrentUser().getId());
    HouseholdGroup g = groupRepo.findByIdAndUserIdIn(id, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy nhóm"));
    householdRepo.findAllInScope(scope).stream()
        .filter(h -> h.getGroup() != null && h.getGroup().getId().equals(id))
        .forEach(h -> h.setGroup(null));
    groupRepo.delete(g);
  }

  @Transactional
  public List<HouseholdGroupResponse> reorderGroups(List<UUID> ids) {
    List<UUID> scope = familyScope.userIds(getCurrentUser().getId());
    Map<UUID, HouseholdGroup> groups = groupRepo.findByUserIdInOrderBySortOrderAscNameAsc(scope).stream()
        .collect(Collectors.toMap(HouseholdGroup::getId, Function.identity()));
    for (int i = 0; i < ids.size(); i++) {
      HouseholdGroup g = groups.get(ids.get(i));
      if (g != null) g.setSortOrder(i);
    }
    return getGroups();
  }

  private HouseholdGroup resolveGroup(UUID groupId, List<UUID> scope) {
    if (groupId == null) return null;
    return groupRepo.findByIdAndUserIdIn(groupId, scope)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy nhóm"));
  }

  private static HouseholdGroupResponse toGroupResponse(HouseholdGroup g, long count) {
    return HouseholdGroupResponse.builder()
        .id(g.getId()).name(g.getName()).color(g.getColor())
        .sortOrder(g.getSortOrder()).itemCount(count).build();
  }

  // ─── helpers ──────────────────────────────────────────────────────────────

  private Map<UUID, ItemReview> myReviewsByItem(UUID userId, List<HouseholdItem> items) {
    if (items.isEmpty()) return Map.of();
    List<UUID> ids = items.stream().map(HouseholdItem::getId).toList();
    return reviewRepo.findByUserIdAndItemIdIn(userId, ids).stream()
        .collect(Collectors.toMap(r -> r.getItem().getId(), Function.identity(), (a, b) -> a));
  }

  private HouseholdItemResponse toResponse(HouseholdItem h, UUID meId, ItemReview myReview) {
    String addedBy = h.getUser() != null ? FamilyService.displayName(h.getUser()) : null;
    ReviewResponse review = myReview != null ? ReviewResponse.from(myReview, meId, null) : null;
    return HouseholdItemResponse.from(h, meId, addedBy, review);
  }

  private void createLinkedExpense(UUID userId, HouseholdItemRequest request) {
    TransactionRequest txRequest = new TransactionRequest();
    txRequest.setType(TransactionType.EXPENSE);
    txRequest.setAmount(request.getPrice());
    txRequest.setCurrency("VND");
    txRequest.setCategoryId(findShoppingCategoryId(userId));
    txRequest.setWalletId(getDefaultWalletId(userId));
    txRequest.setTransactionDate(request.getPurchaseDate() != null ? request.getPurchaseDate() : VnTime.today());
    txRequest.setNote("Mua " + request.getName().trim()
        + (request.getBrand() != null && !request.getBrand().isBlank() ? " (" + request.getBrand().trim() + ")" : ""));
    transactionService.create(txRequest);
  }

  private UUID findShoppingCategoryId(UUID userId) {
    return categoryRepository.findFirstByUserIdAndTypeAndNameContainingIgnoreCaseOrderByNameAsc(
            userId, TransactionType.EXPENSE, "mua")
        .map(Category::getId)
        .orElse(null);
  }

  private UUID getDefaultWalletId(UUID userId) {
    return walletRepository.findFirstByUserIdAndStatusOrderByCreatedAtDesc(userId, WalletStatus.ACTIVE)
        .map(Wallet::getId)
        .orElseThrow(() -> new AuthException("Bạn cần có ít nhất một ví để ghi giao dịch"));
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
