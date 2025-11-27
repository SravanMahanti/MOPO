package com.mopo.repository;

import com.mopo.entity.InstagramToken;
import com.mopo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InstagramTokenRepository extends JpaRepository<InstagramToken, Long> {
    Optional<InstagramToken> findByUser(User user);
    Optional<InstagramToken> findByUserId(Long userId);
    void deleteByUser(User user);
}
