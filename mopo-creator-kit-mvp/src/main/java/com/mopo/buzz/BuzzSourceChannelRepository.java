package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BuzzSourceChannelRepository extends JpaRepository<BuzzSourceChannel, Long> {

    Optional<BuzzSourceChannel> findByTrackedMovieIdAndYoutubeChannelId(Long trackedMovieId, String youtubeChannelId);
    List<BuzzSourceChannel> findByTrackedMovieId(Long trackedMovieId);
}
