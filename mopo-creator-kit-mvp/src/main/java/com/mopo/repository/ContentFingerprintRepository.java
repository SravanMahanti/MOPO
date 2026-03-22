package com.mopo.repository;

import com.mopo.entity.ContentFingerprint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ContentFingerprintRepository extends JpaRepository<ContentFingerprint, Long> {

    List<ContentFingerprint> findByMovieId(Long movieId);

    List<ContentFingerprint> findByFingerprintHash(String fingerprintHash);

    boolean existsByMovieIdAndFingerprintHash(Long movieId, String fingerprintHash);

    List<ContentFingerprint> findByFingerprintHashAndMovieIdNot(String hash, Long excludeMovieId);
}
