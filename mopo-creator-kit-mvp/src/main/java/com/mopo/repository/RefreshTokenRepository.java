package com.mopo.repository;

import com.mopo.entity.RefreshToken;
import com.mopo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByJti(String jti);

    List<RefreshToken> findByUser(User user);

    void deleteByJti(String jti);
}
