package com.mopo.repository;

import com.mopo.entity.ActorMagicLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ActorMagicLinkRepository extends JpaRepository<ActorMagicLink, Long> {
    Optional<ActorMagicLink> findByToken(String token);
}
