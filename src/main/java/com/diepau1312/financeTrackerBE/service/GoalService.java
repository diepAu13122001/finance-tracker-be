package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.goal.GoalRequest;
import com.diepau1312.financeTrackerBE.dto.goal.GoalResponse;
import com.diepau1312.financeTrackerBE.entity.Category;
import com.diepau1312.financeTrackerBE.entity.Goal;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.exception.PlanUpgradeRequiredException;
import com.diepau1312.financeTrackerBE.repository.CategoryRepository;
import com.diepau1312.financeTrackerBE.repository.GoalRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Mục tiêu tài chính (Plus+). Mỗi mục tiêu gắn với 1 danh mục và số tiền cần đạt;
 * tiến độ = tổng giao dịch của danh mục (kể cả danh mục con) từ ngày bắt đầu.
 */
@Service
@RequiredArgsConstructor
public class GoalService {

  /** Gói Plus: tối đa 5 mục tiêu. Premium: không giới hạn. */
  static final int PLUS_MAX_GOALS = 5;
  /** Số mục tiêu ghim lên trang chủ tối đa (mọi gói). */
  static final int MAX_PINNED = 3;

  private final GoalRepository goalRepository;
  private final CategoryRepository categoryRepository;
  private final UserRepository userRepository;

  // ─── Queries ──────────────────────────────────────────────────────────────

  @Transactional(readOnly = true)
  public List<GoalResponse> getAll() {
    User user = getCurrentUser();
    LocalDate today = LocalDate.now();
    return goalRepository.findAllByUserId(user.getId()).stream()
        .map(g -> toResponse(g, user.getId(), today))
        .toList();
  }

  // ─── Commands ─────────────────────────────────────────────────────────────

  @Transactional
  public GoalResponse create(GoalRequest req) {
    User user = getCurrentUser();

    if ("PLUS".equals(SecurityUtil.getCurrentUserPlan())
        && goalRepository.countByUserId(user.getId()) >= PLUS_MAX_GOALS) {
      throw new PlanUpgradeRequiredException("PREMIUM",
          "Gói Plus tạo tối đa " + PLUS_MAX_GOALS + " mục tiêu. Nâng cấp Premium để tạo không giới hạn.");
    }

    boolean pin = Boolean.TRUE.equals(req.getPinned());
    if (pin) requirePinSlot(user.getId());

    Category category = findOwnCategory(req.getCategoryId(), user.getId());
    LocalDate start = req.getStartDate() != null ? req.getStartDate() : LocalDate.now();
    validateDates(start, req.getDeadline());

    Goal goal = Goal.builder()
        .user(user)
        .category(category)
        .name(resolveName(req.getName(), category))
        .targetAmount(req.getTargetAmount())
        .startDate(start)
        .deadline(req.getDeadline())
        .chartType(req.getChartType() != null ? req.getChartType() : Goal.ChartType.RING)
        .pinned(pin)
        .sortOrder((int) goalRepository.countByUserId(user.getId()))
        .build();

    goalRepository.save(goal);
    return toResponse(goal, user.getId(), LocalDate.now());
  }

  @Transactional
  public GoalResponse update(UUID id, GoalRequest req) {
    User user = getCurrentUser();
    Goal goal = findOwnGoal(id, user.getId());

    Category category = findOwnCategory(req.getCategoryId(), user.getId());
    LocalDate start = req.getStartDate() != null ? req.getStartDate() : goal.getStartDate();
    validateDates(start, req.getDeadline());

    if (req.getPinned() != null && req.getPinned() && !goal.isPinned()) {
      requirePinSlot(user.getId());
    }

    goal.setCategory(category);
    goal.setName(resolveName(req.getName(), category));
    goal.setTargetAmount(req.getTargetAmount());
    goal.setStartDate(start);
    goal.setDeadline(req.getDeadline());
    if (req.getChartType() != null) goal.setChartType(req.getChartType());
    if (req.getPinned() != null) goal.setPinned(req.getPinned());

    return toResponse(goal, user.getId(), LocalDate.now());
  }

  @Transactional
  public GoalResponse setPinned(UUID id, boolean pinned) {
    User user = getCurrentUser();
    Goal goal = findOwnGoal(id, user.getId());
    if (pinned && !goal.isPinned()) requirePinSlot(user.getId());
    goal.setPinned(pinned);
    return toResponse(goal, user.getId(), LocalDate.now());
  }

  /** Sắp xếp lại — chỉ đổi thứ tự các mục tiêu của chính user, id lạ bị bỏ qua. */
  @Transactional
  public List<GoalResponse> reorder(List<UUID> ids) {
    User user = getCurrentUser();
    List<Goal> goals = goalRepository.findAllByUserId(user.getId());
    Map<UUID, Integer> position = new HashMap<>();
    for (int i = 0; i < ids.size(); i++) position.putIfAbsent(ids.get(i), i);

    // Mục tiêu không có trong danh sách giữ thứ tự cũ, xếp sau cùng
    int next = ids.size();
    for (Goal g : goals) {
      Integer pos = position.get(g.getId());
      g.setSortOrder(pos != null ? pos : next++);
    }
    LocalDate today = LocalDate.now();
    return goals.stream()
        .sorted((a, b) -> Integer.compare(a.getSortOrder(), b.getSortOrder()))
        .map(g -> toResponse(g, user.getId(), today))
        .toList();
  }

  @Transactional
  public void delete(UUID id) {
    User user = getCurrentUser();
    goalRepository.delete(findOwnGoal(id, user.getId()));
  }

  // ─── Progress (thuần, dễ test) ────────────────────────────────────────────

  /**
   * Tính các chỉ số tiến độ. Tách riêng để unit test không cần DB.
   */
  static GoalResponse.GoalResponseBuilder progress(Goal goal, long current, LocalDate today) {
    long target = goal.getTargetAmount();
    long safeCurrent = Math.max(0, current);
    long remaining = Math.max(0, target - safeCurrent);
    boolean achieved = safeCurrent >= target;
    int percent = (int) Math.min(100, Math.floor(safeCurrent * 100.0 / target));

    Long daysLeft = null;
    Long monthlyRequired = null;
    if (goal.getDeadline() != null) {
      daysLeft = ChronoUnit.DAYS.between(today, goal.getDeadline());
      if (!achieved) {
        // Số tháng còn lại, làm tròn lên, ít nhất 1 (quá hạn → cần ngay toàn bộ)
        long months = Math.max(1, (long) Math.ceil(Math.max(0, daysLeft) / 30.0));
        monthlyRequired = (long) Math.ceil((double) remaining / months);
      }
    }

    return GoalResponse.builder()
        .targetAmount(target)
        .currentAmount(safeCurrent)
        .remainingAmount(remaining)
        .progressPercent(percent)
        .achieved(achieved)
        .daysLeft(daysLeft)
        .monthlyRequired(monthlyRequired);
  }

  // ─── Helpers ──────────────────────────────────────────────────────────────

  private GoalResponse toResponse(Goal g, UUID userId, LocalDate today) {
    Category c = g.getCategory();
    LocalDate end = today.isBefore(g.getStartDate()) ? g.getStartDate() : today;
    long current = goalRepository.sumCategoryAmount(userId, c.getId(), g.getStartDate(), end);
    return progress(g, current, today)
        .id(g.getId())
        .name(g.getName())
        .categoryId(c.getId())
        .categoryName(c.getName())
        .categoryIcon(c.getIcon())
        .categoryColor(c.getColor())
        .categoryType(c.getType())
        .startDate(g.getStartDate())
        .deadline(g.getDeadline())
        .chartType(g.getChartType())
        .pinned(g.isPinned())
        .sortOrder(g.getSortOrder())
        .build();
  }

  private void requirePinSlot(UUID userId) {
    if (goalRepository.countByUserIdAndPinnedTrue(userId) >= MAX_PINNED) {
      throw new AuthException("Chỉ ghim tối đa " + MAX_PINNED + " mục tiêu lên trang chủ");
    }
  }

  private static void validateDates(LocalDate start, LocalDate deadline) {
    if (deadline != null && deadline.isBefore(start)) {
      throw new AuthException("Hạn chót phải sau ngày bắt đầu");
    }
  }

  private static String resolveName(String name, Category category) {
    return (name == null || name.isBlank()) ? category.getName() : name.trim();
  }

  private Category findOwnCategory(UUID categoryId, UUID userId) {
    return categoryRepository.findByIdAndUserId(categoryId, userId)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục"));
  }

  private Goal findOwnGoal(UUID id, UUID userId) {
    return goalRepository.findByIdAndUserId(id, userId)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy mục tiêu"));
  }

  private User getCurrentUser() {
    return userRepository.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user"));
  }
}
