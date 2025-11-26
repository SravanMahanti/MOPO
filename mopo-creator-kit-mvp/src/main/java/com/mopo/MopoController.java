package com.mopo;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api")
public class MopoController {

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private AssetRepository assetRepository;

    private static final int ASSET_LIMIT = 10; // Pro Tier Limit

    @PostMapping("/campaigns")
    public Campaign createCampaign(@RequestBody Campaign campaign) {
        return campaignRepository.save(campaign);
    }

    @GetMapping("/campaigns/{id}")
    public ResponseEntity<Campaign> getCampaign(@PathVariable Long id) {
        return campaignRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/generate/{campaignId}")
    public ResponseEntity<Object> generateAssets(@PathVariable Long campaignId) {
        Optional<Campaign> campaignOpt = campaignRepository.findById(campaignId);
        if (campaignOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Campaign campaign = campaignOpt.get();

        if (campaign.getAssets().size() >= ASSET_LIMIT) {
            return ResponseEntity.badRequest().body("Asset generation limit reached for this campaign's tier.");
        }

        // Simulate asset generation
        List<Asset> newAssets = List.of(
                createAsset("Vertical Video Ad", "Instagram Reels, TikTok", campaign),
                createAsset("Square Feed Ad", "Facebook/Instagram In-Feed", campaign),
                createAsset("Bumper Ad (6 sec clip)", "YouTube Pre-Roll", campaign),
                createAsset("Quote Card Image", "Twitter, Instagram", campaign)
        );

        assetRepository.saveAll(newAssets);

        return ResponseEntity.ok(campaignRepository.findById(campaignId));
    }

    private Asset createAsset(String format, String platform, Campaign campaign) {
        Asset asset = new Asset();
        asset.setFormat(format);
        asset.setPlatform(platform);
        asset.setCampaign(campaign);
        // use campaign poster as thumbnail if available
        String poster = campaign.getImageUrl();
        if (poster == null || poster.isBlank()) {
            poster = "https://via.placeholder.com/400x225.png?text=Asset";
        }
        asset.setImageUrl(poster);
        return asset;
    }
}
