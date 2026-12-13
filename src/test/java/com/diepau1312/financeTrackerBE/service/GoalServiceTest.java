package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.goal.GoalRequest;
import com.diepau1312.financeTrackerBE.dto.goal.GoalResponse;
import com.diepau1312.financeTrackerBE.entity.Category;
import com.diepau1312.financeTrackerBE.entity.Goal;
import com.diepau1312.financeTrackerBE.entity.Transaction.TransactionType;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.exception.PlanUpgradeRequiredException;
import com.diepau1312.financeTrackerBE.repository.CategoryRepository;
import com.diepau1312.financeTrackerBE.repository.GoalRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("GoalService Tests")
class GoalServiceTest {

  @Mock private GoalRepository goalRepository;
  @Mock private CategoryRepository categoryRepository;
  @Mock private UserRepository userRepository;
  @InjectMocks private GoalService goalService;

  private static final String EMAIL = "goal@test.vn";
  private static final UUID USER_ID = UUID.randomUUID();
  private static final UUID CAT_ID = UUID.randomUUID();

  private MockedStatic<SecurityUtil> security;
  private Category category;

  @BeforeEach
  void setUp() {
    User user = User.builder().id(USER_ID).email(EMAIL).build();
    category = Category.builder().id(CAT_ID).user(user).name("Tiết kiệm mua xe")
        .icon("car").color("#22c55e").type(TransactionType.EXPENSE).build();

    security = mockStatic(SecurityUtil.class);
    security.when(SecurityUtil::getCurrentUserEmail).thenReturn(EMAIL);
    security.when(SecurityUtil::getCurrentUserPlan).thenReturn("PLUS");

    when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    when(categoryRepository.findByIdAndUserId(CAT_ID, USER_ID)).thenReturn(Optional.of(category));
    when(goalRepository.save(any(Goal.class))).thenAnswer(inv -> inv.getArgument(0));
    when(goalRepository.sumCategoryAmount(any(), any(), any(), any())).thenReturn(0L);
  }

  @AfterEach
  void tearDown() {
    security.close();
  }

  private GoalRequest request(long target) {
    return GoalRequest.builder().categoryId(CAT_ID).targetAmount(target).build();
  }

  // ── progress() ─────────────────────────────────────────────────────────────

  @Nested
  @DisplayName("progress()")
  class Progress {

    private Goal goal(long target, LocalDate deadline) {
      return Goal.builder().targetAmount(target).startDate(LocalDate.of(2026, 1, 1)).deadline(deadline).build();
    }

    @Test
    @DisplayName("Tính %, số còn thiếu và số cần mỗi tháng")
    void computesPercentRemainingMonthly() {
      LocalDate today = LocalDate.of(2026, 1, 1);
      GoalResponse r = GoalService.progress(goal(10_000_000L, today.plusDays(90)), 2_500_000L, today).build();

      assertThat(r.getProgressPercent()).isEqualTo(25);
      assertThat(r.getRemainingAmount()).isEqualTo(7_500_000L);
      assertThat(r.isAchieved()).isFalse();
      assertThat(r.getDaysLeft()).isEqualTo(90);
      assertThat(r.getMonthlyRequired()).isEqualTo(2_500_000L); // 7.5tr / 3 tháng
    }

    @Test
    @DisplayName("Vượt mục tiêu → 100%, đã đạt, không cần thêm")
    void capsAtHundred() {
      GoalResponse r = GoalService.progress(goal(1_000_000L, LocalDate.of(2026, 6, 1)), 1_500_000L,
          LocalDate.of(2026, 2, 1)).build();

      assertThat(r.getProgressPercent()).isEqualTo(100);
      assertThat(r.isAchieved()).isTrue();
      assertThat(r.getRemainingAmount()).isZero();
      assertThat(r.getMonthlyRequired()).isNull();
    }

    @Test
    @DisplayName("Quá hạn → cần toàn bộ số còn thiếu ngay, daysLeft âm")
    void overdue() {
      GoalResponse r = GoalService.progress(goal(1_000_000L, LocalDate.of(2026, 1, 10)), 400_000L,
          LocalDate.of(2026, 1, 20)).build();

      assertThat(r.getDaysLeft()).isEqualTo(-10);
      assertThat(r.getMonthlyRequired()).isEqualTo(600_000L);
    }

    @Test
    @DisplayName("Không có hạn → không tính daysLeft / monthlyRequired")
    void noDeadline() {
      GoalResponse r = GoalService.progress(goal(1_000_000L, null), 0L, LocalDate.of(2026, 1, 1)).build();
      assertThat(r.getDaysLeft()).isNull();
      assertThat(r.getMonthlyRequired()).isNull();
      assertThat(r.getProgressPercent()).isZero();
    }
  }

  // ── create() ───────────────────────────────────────────────────────────────

  @Nested
  @DisplayName("create()")
  class Create {

    @Test
    @DisplayName("Tên trống → dùng tên danh mục, mặc định RING, ngày bắt đầu hôm nay")
    void defaults() {
      when(goalRepository.sumCategoryAmount(eq(USER_ID), eq(CAT_ID), any(), any())).thenReturn(3_000_000L);

      GoalResponse r = goalService.create(request(12_000_000L));

      assertThat(r.getName()).isEqualTo("Tiết kiệm mua xe");
      assertThat(r.getChartType()).isEqualTo(Goal.ChartType.RING);
      assertThat(r.getStartDate()).isEqualTo(LocalDate.now());
      assertThat(r.getCurrentAmount()).isEqualTo(3_000_000L);
      assertThat(r.getProgressPercent()).isEqualTo(25);
      verify(goalRepository).save(any(Goal.class));
    }

    @Test
    @DisplayName("Plus đã có 5 mục tiêu → yêu cầu Premium")
    void plusLimit() {
      when(goalRepository.countByUserId(USER_ID)).thenReturn(5L);

      assertThatThrownBy(() -> goalService.create(request(1_000L)))
          .isInstanceOf(PlanUpgradeRequiredException.class)
          .extracting("requiredPlan").isEqualTo("PREMIUM");
      verify(goalRepository, never()).save(any());
    }

    @Test
    @DisplayName("Premium không bị giới hạn số mục tiêu")
    void premiumUnlimited() {
      security.when(SecurityUtil::getCurrentUserPlan).thenReturn("PREMIUM");
      when(goalRepository.countByUserId(USER_ID)).thenReturn(50L);

      assertThatCode(() -> goalService.create(request(1_000L))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Đã ghim 3 → không ghim thêm được")
    void pinLimit() {
      when(goalRepository.countByUserIdAndPinnedTrue(USER_ID)).thenReturn(3L);
      GoalRequest req = request(1_000L);
      req.setPinned(true);

      assertThatThrownBy(() -> goalService.create(req)).isInstanceOf(AuthException.class);
    }

    @Test
    @DisplayName("Danh mục của người khác → NotFound")
    void foreignCategory() {
      UUID other = UUID.randomUUID();
      when(categoryRepository.findByIdAndUserId(other, USER_ID)).thenReturn(Optional.empty());
      GoalRequest req = GoalRequest.builder().categoryId(other).targetAmount(1_000L).build();

      assertThatThrownBy(() -> goalService.create(req)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Hạn chót trước ngày bắt đầu → lỗi")
    void deadlineBeforeStart() {
      GoalRequest req = request(1_000L);
      req.setStartDate(LocalDate.of(2026, 5, 1));
      req.setDeadline(LocalDate.of(2026, 4, 1));

      assertThatThrownBy(() -> goalService.create(req)).isInstanceOf(AuthException.class);
    }
  }

  // ── pin / reorder / delete ─────────────────────────────────────────────────

  @Test
  @DisplayName("Mục tiêu của người khác → NotFound khi ghim/xóa")
  void ownershipOnPinAndDelete() {
    UUID id = UUID.randomUUID();
    when(goalRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> goalService.setPinned(id, true)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> goalService.delete(id)).isInstanceOf(NotFoundException.class);
    verify(goalRepository, never()).delete(any());
  }

  @Test
  @DisplayName("Sắp xếp lại: theo thứ tự gửi lên, id lạ bị bỏ qua, mục tiêu thiếu xếp cuối")
  void reorder() {
    Goal a = Goal.builder().id(UUID.randomUUID()).category(category).name("A").targetAmount(1L)
        .startDate(LocalDate.now()).sortOrder(0).build();
    Goal b = Goal.builder().id(UUID.randomUUID()).category(category).name("B").targetAmount(1L)
        .startDate(LocalDate.now()).sortOrder(1).build();
    Goal c = Goal.builder().id(UUID.randomUUID()).category(category).name("C").targetAmount(1L)
        .startDate(LocalDate.now()).sortOrder(2).build();
    when(goalRepository.findAllByUserId(USER_ID)).thenReturn(List.of(a, b, c));

    List<GoalResponse> result = goalService.reorder(List.of(c.getId(), UUID.randomUUID(), a.getId()));

    assertThat(result).extracting(GoalResponse::getName).containsExactly("C", "A", "B");
  }
}
