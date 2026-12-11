package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDate;

public interface BuzzDailyAggRepository extends JpaRepository<BuzzDailyAgg, Long> {

    Optional<BuzzDailyAgg> findByTrackedMovieIdAndAggDate(Long trackedMovieId, LocalDate aggDate);
    List<BuzzDailyAgg> findByTrackedMovieIdAndAggDateBetweenOrderByAggDateAsc(Long trackedMovieId, LocalDate from, LocalDate to);
}
