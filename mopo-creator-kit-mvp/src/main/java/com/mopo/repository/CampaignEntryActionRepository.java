package com.mopo.repository;

import com.mopo.entity.CampaignEntryAction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CampaignEntryActionRepository extends JpaRepository<CampaignEntryAction, Long> {

    List<CampaignEntryAction> findByCampaignIdAndEnabledTrue(Long campaignId);

    List<CampaignEntryAction> findByCampaignId(Long campaignId);
}
