package com.flowops360.modules.identity.infrastructure;

import com.flowops360.modules.identity.domain.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);
    List<RefreshToken> findByTokenFamilyAndRevokedAtIsNull(String tokenFamily);
    List<RefreshToken> findByUserIdAndRevokedAtIsNull(Long userId);
}
