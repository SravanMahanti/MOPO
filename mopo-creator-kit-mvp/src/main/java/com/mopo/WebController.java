package com.mopo;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller("uiWebController")
public class WebController {

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private MopoController mopoController; // Reuse the existing API controller logic

    @PostMapping("/campaigns")
    public String createCampaign(@RequestParam String name, @RequestParam String client) {
        Campaign campaign = new Campaign();
        campaign.setName(name);
        campaign.setClient(client);
        campaignRepository.save(campaign);
        return "redirect:/";
    }

    @GetMapping("/campaigns/{id}")
    public String campaignDetails(@PathVariable Long id, Model model) {
        model.addAttribute("campaign", campaignRepository.findById(id).orElse(null));
        return "campaign-details";
    }

    @PostMapping("/generate/{campaignId}")
    public String generateAssets(@PathVariable Long campaignId) {
        mopoController.generateAssets(campaignId);
        return "redirect:/campaigns/" + campaignId;
    }
}
