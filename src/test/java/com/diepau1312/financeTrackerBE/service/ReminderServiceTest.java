package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.reminder.ReminderPayRequest;
import com.diepau1312.financeTrackerBE.dto.reminder.ReminderRequest;
import com.diepau1312.financeTrackerBE.dto.transaction.TransactionRequest;
import com.diepau1312.financeTrackerBE.entity.Reminder;
import com.diepau1312.financeTrackerBE.entity.Reminder.RepeatRule;
import com.diepau1312.financeTrackerBE.entity.Transaction.TransactionType;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.Wallet;
import com.diepau1312.financeTrackerBE.exception.PlanUpgradeRequiredException;
import com.diepau1312.financeTrackerBE.repository.*;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("ReminderService — nhắc việc tiền nhà / trả nợ")
class ReminderServiceTest {

  private final ReminderRepository repo = mock(ReminderRepository.class);
  private final UserRepository userRepo = mock(UserRepository.class);
  private final WalletRepository walletRepo = mock(WalletRepository.class);
  private final CategoryRepository categoryRepo = mock(CategoryRepository.class);
  private final FamilyScope scope = mock(FamilyScope.class);
  private final TransactionService txService = mock(TransactionService.class);
  private final NotificationService notif = mock(NotificationService.class);
  private final ReminderService service =
      new ReminderService(repo, userRepo, walletRepo, categoryRepo, scope, txService, notif);

  private MockedStatic<SecurityUtil> security;
  private final User me = User.builder().id(UUID.randomUUID()).email("me@x.vn").firstName("Minh").build();

  @BeforeEach
  void setUp() {
    security = mockStatic(SecurityUtil.class);
    security.when(SecurityUtil::getCurrentUserEmail).thenReturn("me@x.vn");
    when(userRepo.findByEmail("me@x.vn")).thenReturn(Optional.of(me));
    when(scope.userIds(me.getId())).thenReturn(List.of(me.getId()));
    when(repo.save(any())).thenAnswer(inv -> {
      Reminder r = inv.getArgument(0);
      if (r.getId() == null) r.setId(UUID.randomUUID());
      return r;
    });
  }

  @AfterEach
  void tearDown() {
    security.close();
    SecurityContextHolder.clearContext();
  }

  private void loginAs(String plan) {
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
        "me@x.vn", null, List.of(new SimpleGrantedAuthority("PLAN_" + plan))));
  }

  private Reminder reminder(LocalDate due, RepeatRule rule) {
    return Reminder.builder().id(UUID.randomUUID()).user(me).title("Tiền nhà").amount(5_000_000L)
        .dueDate(due).anchorDay((short) due.getDayOfMonth()).repeatRule(rule).remindBeforeDays(3)
        .shared(false).active(true).build();
  }

  @Test
  @DisplayName("Lặp hằng tháng giữ ngày gốc: 31/1 → 28/2 → 31/3")
  void monthlyKeepsAnchorDay() {
    Reminder r = reminder(LocalDate.of(2027, 1, 31), RepeatRule.MONTHLY);
    ReminderService.advance(r);
    assertThat(r.getDueDate()).isEqualTo(LocalDate.of(2027, 2, 28));
    ReminderService.advance(r);
    assertThat(r.getDueDate()).isEqualTo(LocalDate.of(2027, 3, 31));
  }

  @Test
  @DisplayName("Không lặp → trả xong thì tắt")
  void oneOffDeactivates() {
    Reminder r = reminder(LocalDate.of(2027, 1, 10), RepeatRule.NONE);
    ReminderService.advance(r);
    assertThat(r.getActive()).isFalse();
  }

  @Test
  @DisplayName("Gói Free tối đa 3 nhắc việc")
  void freeLimit() {
    loginAs("FREE");
    when(repo.countByUserIdAndActiveTrue(me.getId())).thenReturn(3L);
    ReminderRequest req = new ReminderRequest();
    req.setTitle("Điện");
    req.setDueDate(LocalDate.of(2027, 1, 5));
    assertThatThrownBy(() -> service.create(req)).isInstanceOf(PlanUpgradeRequiredException.class);
  }

  @Test
  @DisplayName("Gói Plus không giới hạn")
  void plusUnlimited() {
    loginAs("PLUS");
    ReminderRequest req = new ReminderRequest();
    req.setTitle("Điện");
    req.setDueDate(LocalDate.of(2027, 1, 5));
    var res = service.create(req);
    assertThat(res.getTitle()).isEqualTo("Điện");
    verify(repo, never()).countByUserIdAndActiveTrue(any());
  }

  @Test
  @DisplayName("Thông báo: còn 2 ngày → SOON; quá hạn → OVERDUE; còn 10 ngày → chưa báo")
  void dueNotifications() {
    LocalDate today = LocalDate.of(2026, 12, 14);
    Reminder soon = reminder(today.plusDays(2), RepeatRule.MONTHLY);
    Reminder late = reminder(today.minusDays(1), RepeatRule.MONTHLY);
    Reminder far = reminder(today.plusDays(10), RepeatRule.MONTHLY);
    when(repo.findActiveDueBefore(any())).thenReturn(List.of(soon, late, far));
    when(notif.notify(any(), any(), any(), any(), any(), any(), any())).thenReturn(true);

    int created = service.sendDueNotifications(today);

    assertThat(created).isEqualTo(2);
    verify(notif).notify(eq(me), eq("REMINDER_DUE"), contains("Sắp tới hạn"), contains("5.000.000đ"),
        eq(soon.getId()), eq("/reminders"), eq("REM:" + soon.getId() + ":" + soon.getDueDate() + ":SOON"));
    verify(notif).notify(eq(me), eq("REMINDER_OVERDUE"), any(), contains("quá hạn 1 ngày"),
        eq(late.getId()), eq("/reminders"), any());
  }

  @Test
  @DisplayName("Trả nợ thẻ tín dụng → ghi giao dịch CHUYỂN KHOẢN tới ví nợ, chuyển sang tháng sau")
  void payDebtCreatesTransfer() {
    Wallet debt = Wallet.builder().id(UUID.randomUUID()).type(Wallet.WalletType.DEBT).build();
    Wallet bank = Wallet.builder().id(UUID.randomUUID()).type(Wallet.WalletType.NORMAL).build();
    Reminder r = reminder(LocalDate.of(2026, 12, 25), RepeatRule.MONTHLY);
    r.setWalletId(debt.getId());
    when(repo.findById(r.getId())).thenReturn(Optional.of(r));
    when(walletRepo.findByIdAndUserId(debt.getId(), me.getId())).thenReturn(Optional.of(debt));
    when(walletRepo.findByIdAndUserId(bank.getId(), me.getId())).thenReturn(Optional.of(bank));

    ReminderPayRequest pay = new ReminderPayRequest();
    pay.setCreateTransaction(true);
    pay.setWalletId(bank.getId());
    service.markPaid(r.getId(), pay);

    ArgumentCaptor<TransactionRequest> tx = ArgumentCaptor.forClass(TransactionRequest.class);
    verify(txService).create(tx.capture());
    assertThat(tx.getValue().getType()).isEqualTo(TransactionType.TRANSFER);
    assertThat(tx.getValue().getTargetWalletId()).isEqualTo(debt.getId());
    assertThat(tx.getValue().getAmount()).isEqualTo(5_000_000L);
    assertThat(r.getDueDate()).isEqualTo(LocalDate.of(2027, 1, 25));
  }
}
