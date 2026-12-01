package com.mopo.repository;

import com.mopo.entity.LeakFinding;
import com.mopo.entity.PiracyAlert;
import com.mopo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PiracyAlertRepository extends JpaRepository<PiracyAlert, Long> {

    List<PiracyAlert> findByUserOrderBySentAtDesc(User user);

    boolean existsByFinding(LeakFinding finding);
}
