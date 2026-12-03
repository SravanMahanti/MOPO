package com.mopo.service;

import com.mopo.entity.RefreshToken;
import com.mopo.entity.User;
import com.mopo.repository.RefreshTokenRepository;
import com.mopo.security.JwtTokenProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Server-side refresh-token store. A refresh JWT is accepted only if its
 * {@code jti} has a live record here — issuing a record on login/register/
 * Google sign-in/refresh, revoking it on rotation and logout.
 */
@Service
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtTokenProvider jwtTokenProvider;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository,
                               JwtTokenProvider jwtTokenProvider) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    /** Record a newly issued refresh token (jti taken from the JWT itself). */
    @Transactional
    public RefreshToken issue(User user, String refreshTokenJwt) {
        String jti = jwtTokenProvider.getJti(refreshTokenJwt);
        LocalDateTime expiresAt = LocalDateTime.now()
                .plusNanos(jwtTokenProvider.getRefreshExpirationMs() * 1_000_000L);
        RefreshToken record = new RefreshToken(jti, user, expiresAt);
        return refreshTokenRepository.save(record);
    }

    /** The record for this refresh JWT, if it is still usable (exists, not revoked, not expired). */
    @Transactional(readOnly = true)
    public Optional<RefreshToken> findUsable(String refreshTokenJwt) {
        String jti = jwtTokenProvider.getJti(refreshTokenJwt);
        if (jti == null) {
            return Optional.empty();
        }
        return refreshTokenRepository.findByJti(jti)
                .filter(RefreshToken::isUsable)
                .map(record -> {
                    // Initialize the lazy user association inside this transaction:
                    // callers use record.getUser() after the transaction closes.
                    record.getUser().getEmail();
                    return record;
                });
    }

    /** Revoke one refresh token by its JWT (no-op if unknown — logout is idempotent). */
    @Transactional
    public void revoke(String refreshTokenJwt) {
        String jti = jwtTokenProvider.getJti(refreshTokenJwt);
        if (jti == null) {
            return;
        }
        refreshTokenRepository.findByJti(jti).ifPresent(record -> {
            record.setRevoked(true);
            refreshTokenRepository.save(record);
        });
    }

    /** Revoke every refresh token belonging to a user (e.g. password change, admin action). */
    @Transactional
    public void revokeAllForUser(User user) {
        refreshTokenRepository.findByUser(user).forEach(record -> {
            if (!record.isRevoked()) {
                record.setRevoked(true);
                refreshTokenRepository.save(record);
            }
        });
    }
}
