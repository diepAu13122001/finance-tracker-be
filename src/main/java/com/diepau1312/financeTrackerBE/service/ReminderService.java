package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.reminder.*;
import com.diepau1312.financeTrackerBE.dto.transaction.TransactionRequest;
import com.diepau1312.financeTrackerBE.entity.Reminder;
import com.diepau1312.financeTrackerBE.entity.Reminder.Kind;
import com.diepau1312.financeTrackerBE.entity.Reminder.RepeatRule;
import com.diepau1312.financeTrackerBE.entity.Transaction.TransactionType;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.Wallet;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.exception.PlanUpgradeRequiredException;
import com.diepau1312.financeTrackerBE.repository.*;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import com.diepau1312.financeTrackerBE.util.VnTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Nhắc việc: tới hạn đóng tiền nhà, trả nợ, hóa đơn, học phí...
 * - FREE tối đa 3 nhắc việc đang bật; PLUS/PREMIUM không giới hạn.
 * - Nhắc việc "chia sẻ" hiện với cả gia đình và ai trong nhà cũng được nhắc / đánh dấu đã trả.
 * - Lặp lại: tuần / tháng / quý / năm; giữ ngày gốc (31 → 28/2 → 31/3).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReminderService {

  public static final int FREE_LIMIT = 3;
  private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM");

  private final ReminderRepository reminderRepo;
  private final UserRepository userRepo;
  private final WalletRepository walletRepo;
  private final CategoryRepository categoryRepo;
  private final FamilyScope familyScope;
  private final TransactionService transactionService;
  private final NotificationService notificationService;

  private User currentUser() {
    return userRepo.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user"));
  }

  // ─── Đọc ──────────────────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public List<ReminderResponse> list(boolean includeDone) {
    User me = currentUser();
    LocalDate today = VnTime.today();
    return reminderRepo.findVisible(me.getId(), familyScope.userIds(me.getId())).stream()
        .filter(r -> includeDone || r.getActive())
        .map(r -> toResponse(r, me.getId(), today))
        .toList();
  }

  @Transactional(readOnly = true)
  public ReminderSummary summary() {
    User me = currentUser();
    LocalDate today = VnTime.today();
    List<Reminder> active = reminderRepo.findVisible(me.getId(), familyScope.userIds(me.getId())).stream()
        .filter(Reminder::getActive).toList();
    int overdue = 0, due7 = 0;
    long amount30 = 0;
    for (Reminder r : active) {
      long d = ChronoUnit.DAYS.between(today, r.getDueDate());
      if (d < 0) overdue++;
      else if (d <= 7) due7++;
      if (d <= 30 && r.getAmount() != null) amount30 += r.getAmount();
    }
    Reminder next = active.stream().min(Comparator.comparing(Reminder::getDueDate)).orElse(null);
    return ReminderSummary.builder().overdue(overdue).dueIn7Days(due7).amountDueNext30Days(amount30)
        .next(next != null ? toResponse(next, me.getId(), today) : null).build();
  }

  // ─── Thêm / sửa / xóa ─────────────────────────────────────────────────────

  @Transactional
  public ReminderResponse create(ReminderRequest req) {
    User me = currentUser();
    if ("FREE".equals(currentPlan()) && reminderRepo.countByUserIdAndActiveTrue(me.getId()) >= FREE_LIMIT) {
      throw new PlanUpgradeRequiredException("PLUS",
          "Gói Miễn phí có tối đa " + FREE_LIMIT + " nhắc việc. Nâng cấp Plus để không giới hạn.");
    }
    Reminder r = Reminder.builder().user(me).build();
    apply(r, req, me);
    return toResponse(reminderRepo.save(r), me.getId(), VnTime.today());
  }

  @Transactional
  public ReminderResponse update(UUID id, ReminderRequest req) {
    User me = currentUser();
    Reminder r = reminderRepo.findByIdAndUserId(id, me.getId())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy nhắc việc (chỉ người tạo được sửa)"));
    apply(r, req, me);
    return toResponse(r, me.getId(), VnTime.today());
  }

  @Transactional
  public void delete(UUID id) {
    User me = currentUser();
    reminderRepo.delete(reminderRepo.findByIdAndUserId(id, me.getId())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy nhắc việc (chỉ người tạo được xóa)")));
  }

  private void apply(Reminder r, ReminderRequest req, User me) {
    r.setTitle(req.getTitle().trim());
    r.setKind(req.getKind() != null ? req.getKind() : Kind.OTHER);
    r.setAmount(req.getAmount());
    r.setDueDate(req.getDueDate());
    r.setAnchorDay((short) req.getDueDate().getDayOfMonth());
    r.setRepeatRule(req.getRepeatRule() != null ? req.getRepeatRule() : RepeatRule.MONTHLY);
    r.setRemindBeforeDays(req.getRemindBeforeDays() != null ? req.getRemindBeforeDays() : 3);
    if (req.getWalletId() != null) {
      walletRepo.findByIdAndUserId(req.getWalletId(), me.getId())
          .orElseThrow(() -> new NotFoundException("Không tìm thấy ví"));
    }
    r.setWalletId(req.getWalletId());
    if (req.getCategoryId() != null) {
      categoryRepo.findByIdAndUserId(req.getCategoryId(), me.getId())
          .orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục"));
    }
    r.setCategoryId(req.getCategoryId());
    r.setShared(Boolean.TRUE.equals(req.getShared()));
    r.setNote(req.getNote() == null || req.getNote().isBlank() ? null : req.getNote().trim());
    r.setActive(true);
  }

  // ─── Đã trả / bỏ qua kỳ này ───────────────────────────────────────────────

  /** Đánh dấu đã trả kỳ hiện tại → chuyển sang kỳ sau (hoặc tắt nếu không lặp). */
  @Transactional
  public ReminderResponse markPaid(UUID id, ReminderPayRequest req) {
    User me = currentUser();
    Reminder r = findVisibleForAction(id, me);

    if (req != null && req.isCreateTransaction()) {
      recordPayment(r, req, me);
    }
    r.setLastPaidAt(LocalDateTime.now());
    advance(r);
    return toResponse(r, me.getId(), VnTime.today());
  }

  /** Bỏ qua kỳ này (không ghi giao dịch). */
  @Transactional
  public ReminderResponse skip(UUID id) {
    User me = currentUser();
    Reminder r = findVisibleForAction(id, me);
    advance(r);
    return toResponse(r, me.getId(), VnTime.today());
  }

  private Reminder findVisibleForAction(UUID id, User me) {
    Reminder r = reminderRepo.findById(id)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy nhắc việc"));
    boolean mine = r.getUser().getId().equals(me.getId());
    boolean sharedToMe = r.getShared() && familyScope.userIds(me.getId()).contains(r.getUser().getId());
    if (!mine && !sharedToMe) throw new NotFoundException("Không tìm thấy nhắc việc");
    if (!r.getActive()) throw new AuthException("Nhắc việc đã hoàn thành");
    return r;
  }

  static void advance(Reminder r) {
    LocalDate next = r.nextDueDate();
    if (next == null) {
      r.setActive(false);
    } else {
      r.setDueDate(next);
    }
  }

  /**
   * Ghi giao dịch tương ứng vào ví CỦA NGƯỜI BẤM:
   * - Nhắc việc gắn với ví nợ (thẻ tín dụng, khoản vay) → giao dịch CHUYỂN KHOẢN trả nợ
   * - Còn lại → giao dịch CHI TIÊU
   */
  private void recordPayment(Reminder r, ReminderPayRequest req, User me) {
    long amount = req.getAmount() != null ? req.getAmount() : (r.getAmount() != null ? r.getAmount() : 0);
    if (amount <= 0) throw new AuthException("Cần số tiền để ghi giao dịch");

    Wallet linked = r.getWalletId() != null
        ? walletRepo.findByIdAndUserId(r.getWalletId(), me.getId()).orElse(null) : null;
    boolean payDebt = linked != null && linked.getType() == Wallet.WalletType.DEBT;

    UUID sourceWalletId = req.getWalletId();
    if (sourceWalletId == null && linked != null && !payDebt) sourceWalletId = linked.getId();
    if (sourceWalletId == null) throw new AuthException("Chọn ví để trả tiền");
    walletRepo.findByIdAndUserId(sourceWalletId, me.getId())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy ví"));

    TransactionRequest tx = new TransactionRequest();
    tx.setAmount(amount);
    tx.setCurrency("VND");
    tx.setWalletId(sourceWalletId);
    tx.setTransactionDate(req.getPaidDate() != null ? req.getPaidDate() : VnTime.today());
    tx.setNote(r.getTitle());
    if (payDebt) {
      if (linked.getId().equals(sourceWalletId)) throw new AuthException("Ví trả phải khác ví nợ");
      tx.setType(TransactionType.TRANSFER);
      tx.setTargetWalletId(linked.getId());
    } else {
      tx.setType(TransactionType.EXPENSE);
      boolean ownCategory = r.getCategoryId() != null
          && categoryRepo.findByIdAndUserId(r.getCategoryId(), me.getId()).isPresent();
      tx.setCategoryId(ownCategory ? r.getCategoryId() : null);
    }
    transactionService.create(tx);
  }

  // ─── Scheduler ────────────────────────────────────────────────────────────

  /**
   * Tạo thông báo cho các nhắc việc tới hạn. Gọi mỗi sáng; idempotent theo kỳ
   * (khóa "REM:<id>:<dueDate>:<giai đoạn>") nên chạy lại nhiều lần không bị trùng.
   * Trả về số thông báo đã tạo.
   */
  @Transactional
  public int sendDueNotifications(LocalDate today) {
    int created = 0;
    for (Reminder r : reminderRepo.findActiveDueBefore(today.plusDays(30))) {
      long d = ChronoUnit.DAYS.between(today, r.getDueDate());
      String stage;
      if (d < 0) stage = "OVERDUE";
      else if (d == 0) stage = "TODAY";
      else if (d <= r.getRemindBeforeDays()) stage = "SOON";
      else continue;

      String amount = r.getAmount() != null ? " " + formatVnd(r.getAmount()) : "";
      String title = switch (stage) {
        case "OVERDUE" -> "Quá hạn: " + r.getTitle();
        case "TODAY" -> "Hôm nay tới hạn: " + r.getTitle();
        default -> "Sắp tới hạn: " + r.getTitle();
      };
      String message = switch (stage) {
        case "OVERDUE" -> r.getTitle() + amount + " đã quá hạn " + (-d) + " ngày (hạn " + r.getDueDate().format(DMY) + ").";
        case "TODAY" -> r.getTitle() + amount + " tới hạn hôm nay.";
        default -> r.getTitle() + amount + " tới hạn sau " + d + " ngày (" + r.getDueDate().format(DMY) + ").";
      };
      String type = "OVERDUE".equals(stage) ? "REMINDER_OVERDUE" : "REMINDER_DUE";
      String key = "REM:" + r.getId() + ":" + r.getDueDate() + ":" + stage;

      for (User u : recipients(r)) {
        if (notificationService.notify(u, type, title, message, r.getId(), "/reminders", key)) created++;
      }
    }
    return created;
  }

  private List<User> recipients(Reminder r) {
    if (!r.getShared()) return List.of(r.getUser());
    List<User> users = new ArrayList<>();
    for (UUID uid : familyScope.userIds(r.getUser().getId())) {
      userRepo.findById(uid).ifPresent(users::add);
    }
    return users;
  }

  // ─── helpers ──────────────────────────────────────────────────────────────

  static String stateOf(Reminder r, LocalDate today) {
    if (!r.getActive()) return "DONE";
    long d = ChronoUnit.DAYS.between(today, r.getDueDate());
    if (d < 0) return "OVERDUE";
    if (d == 0) return "DUE_TODAY";
    if (d <= Math.max(r.getRemindBeforeDays(), 3)) return "DUE_SOON";
    return "UPCOMING";
  }

  private ReminderResponse toResponse(Reminder r, UUID meId, LocalDate today) {
    boolean mine = r.getUser().getId().equals(meId);
    return ReminderResponse.builder()
        .id(r.getId()).title(r.getTitle()).kind(r.getKind().name()).amount(r.getAmount())
        .dueDate(r.getDueDate()).repeatRule(r.getRepeatRule().name()).remindBeforeDays(r.getRemindBeforeDays())
        .walletId(mine ? r.getWalletId() : null).categoryId(mine ? r.getCategoryId() : null)
        .shared(r.getShared()).note(r.getNote()).active(r.getActive()).lastPaidAt(r.getLastPaidAt())
        .daysLeft(ChronoUnit.DAYS.between(today, r.getDueDate()))
        .state(stateOf(r, today))
        .mine(mine)
        .ownerName(FamilyService.displayName(r.getUser()))
        .build();
  }

  private static String currentPlan() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null) return "FREE";
    return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority)
        .filter(a -> a.startsWith("PLAN_")).map(a -> a.substring(5)).findFirst().orElse("FREE");
  }

  static String formatVnd(long v) {
    return String.format(Locale.ROOT, "%,d", v).replace(',', '.') + "đ";
  }
}
