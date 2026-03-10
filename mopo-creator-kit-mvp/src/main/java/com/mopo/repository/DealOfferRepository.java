package com.mopo.repository;

import com.mopo.entity.DealOffer;
import com.mopo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DealOfferRepository extends JpaRepository<DealOffer, Long> {
    List<DealOffer> findByUser(User user);
    List<DealOffer> findByUserOrderByCreatedAtDesc(User user);
}

