package com.diepau1312.financeTrackerBE.service.oauth;

import com.diepau1312.financeTrackerBE.dto.user.LinkedAccountsResponse;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.UserIdentity;
import com.diepau1312.financeTrackerBE.exception.ForbiddenException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.repository.UserIdentityRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Xem và gỡ các tài khoản Google/Facebook/Apple đã liên kết của chính người dùng. */
@Service
@RequiredArgsConstructor
public class LinkedAccountService {

  private final UserRepository userRepo;
  private final UserIdentityRepository identityRepo;
  private final OAuthService oauthService;

  @Transactional(readOnly = true)
  public LinkedAccountsResponse list() {
    User me = me();
    List<LinkedAccountsResponse.Item> items = identityRepo.findByUserIdOrderByCreatedAtAsc(me.getId()).stream()
        .map(i -> new LinkedAccountsResponse.Item(i.getProvider(), i.getEmail(), i.getCreatedAt()))
        .toList();
    return new LinkedAccountsResponse(me.getPasswordHash() != null, oauthService.enabledProviders(), items);
  }

  /** Không cho gỡ cách đăng nhập cuối cùng (chưa có mật khẩu và chỉ còn 1 liên kết) để không bị khóa ngoài. */
  @Transactional
  public LinkedAccountsResponse unlink(String provider) {
    User me = me();
    UserIdentity identity = identityRepo.findByUserIdAndProvider(me.getId(), provider)
        .orElseThrow(() -> new NotFoundException("Chưa liên kết " + provider));
    long count = identityRepo.findByUserIdOrderByCreatedAtAsc(me.getId()).size();
    if (me.getPasswordHash() == null && count <= 1) {
      throw new ForbiddenException("Hãy đặt mật khẩu trước khi gỡ cách đăng nhập cuối cùng");
    }
    identityRepo.delete(identity);
    return list();
  }

  private User me() {
    return userRepo.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user"));
  }
}
