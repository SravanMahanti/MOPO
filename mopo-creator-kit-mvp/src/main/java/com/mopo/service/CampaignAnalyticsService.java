package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CampaignAnalyticsService {

    private final CampaignRepository campaignRepository;
    private final CampaignEntryRepository entryRepository;
    private final CampaignViewRepository viewRepository;
    private final CampaignWinnerRepository winnerRepository;
    private final UserRepository userRepository;

    public CampaignAnalyticsService(CampaignRepository campaignRepository,
                                     CampaignEntryRepository entryRepository,
                                     CampaignViewRepository viewRepository,
                                     CampaignWinnerRepository winnerRepository,
                                     UserRepository userRepository) {
        this.campaignRepository = campaignRepository;
        this.entryRepository = entryRepository;
        this.viewRepository = viewRepository;
        this.winnerRepository = winnerRepository;
        this.userRepository = userRepository;
    }

    public void recordView(Long campaignId, User user) {
        Campaign campaign = campaignRepository.findById(campaignId).orElse(null);
        if (campaign == null) return;
        viewRepository.save(new CampaignView(campaign, user));
    }

    // ──── Full Analytics Payload ────

    public Map<String, Object> getFullAnalytics(Long campaignId) {
        Map<String, Object> data = new LinkedHashMap<>();

        // KPIs
        long totalEntries = entryRepository.sumAllEntriesByCampaignId(campaignId);
        long uniqueParticipants = entryRepository.countDistinctUsersByCampaignId(campaignId);
        long totalViews = viewRepository.countByCampaignId(campaignId);
        long uniqueViewers = viewRepository.countDistinctUsersByCampaignId(campaignId);

        data.put("totalEntries", totalEntries);
        data.put("uniqueParticipants", uniqueParticipants);
        data.put("totalViews", totalViews);
        data.put("uniqueViewers", uniqueViewers);

        Map<String, Long> actionCounts = new LinkedHashMap<>();
        for (Object[] row : entryRepository.countEntriesByActionType(campaignId)) {
            actionCounts.put(((EntryActionType) row[0]).name(), (Long) row[1]);
        }

        long totalShares = actionCounts.entrySet().stream()
                .filter(e -> e.getKey().startsWith("SHARE_"))
                .mapToLong(Map.Entry::getValue).sum();
        long referralCount = actionCounts.getOrDefault("REFER_FRIEND", 0L);

        data.put("totalShares", totalShares);
        data.put("totalReferrals", referralCount);

        double viralCoefficient = uniqueParticipants > 0
                ? Math.round((double) (totalShares + referralCount) / uniqueParticipants * 100.0) / 100.0
                : 0.0;
        data.put("viralCoefficient", viralCoefficient);

        double conversionRate = uniqueViewers > 0
                ? Math.round((double) uniqueParticipants / uniqueViewers * 10000.0) / 100.0
                : 0.0;
        data.put("conversionRate", conversionRate);

        double avgEntriesPerUser = uniqueParticipants > 0
                ? Math.round((double) totalEntries / uniqueParticipants * 10.0) / 10.0
                : 0.0;
        data.put("avgEntriesPerUser", avgEntriesPerUser);

        Campaign campaign = campaignRepository.findById(campaignId).orElse(null);
        if (campaign != null && campaign.getStartDate() != null) {
            long daysActive = ChronoUnit.DAYS.between(campaign.getStartDate().toLocalDate(), LocalDate.now()) + 1;
            data.put("daysActive", daysActive);
            data.put("avgEntriesPerDay", daysActive > 0
                    ? Math.round((double) totalEntries / daysActive * 10.0) / 10.0 : 0);
        }

        // Composite sections
        data.put("socialAmplification", computeSocialAmplification(campaignId, actionCounts, uniqueParticipants));
        data.put("demographics", computeDemographics(campaignId, uniqueParticipants));
        data.put("dailyData", computeDailyTimeSeries(campaignId));
        data.put("hourlyDistribution", computeHourlyDistribution(campaignId));
        data.put("actionBreakdown", computeActionBreakdown(campaignId, actionCounts));
        data.put("topFans", computeTopFans(campaignId));

        return data;
    }

    // ──── Engagement Funnel ────

    public Map<String, Object> getEngagementFunnel(Long campaignId) {
        Map<String, Object> funnel = new LinkedHashMap<>();

        long viewed = viewRepository.countDistinctUsersByCampaignId(campaignId);
        long entered = entryRepository.countDistinctUsersByCampaignId(campaignId);

        List<EntryActionType> shareTypes = List.of(
                EntryActionType.SHARE_WHATSAPP, EntryActionType.SHARE_INSTAGRAM, EntryActionType.SHARE_TWITTER);
        long shared = 0;
        try { shared = entryRepository.countDistinctUsersByActionTypes(campaignId, shareTypes); }
        catch (Exception ignored) {}

        long referred = 0;
        try { referred = entryRepository.countDistinctUsersByActionTypes(campaignId, List.of(EntryActionType.REFER_FRIEND)); }
        catch (Exception ignored) {}

        // If no tracked views, estimate from participants
        if (viewed == 0 && entered > 0) viewed = Math.round(entered * 2.5);

        funnel.put("viewed", viewed);
        funnel.put("entered", entered);
        funnel.put("shared", shared);
        funnel.put("referred", referred);

        funnel.put("viewToEntryRate", viewed > 0
                ? Math.round((double) entered / viewed * 10000.0) / 100.0 : 0.0);
        funnel.put("entryToShareRate", entered > 0
                ? Math.round((double) shared / entered * 10000.0) / 100.0 : 0.0);
        funnel.put("shareToReferRate", shared > 0
                ? Math.round((double) referred / shared * 10000.0) / 100.0 : 0.0);

        return funnel;
    }

    // ──── Conversion Tracking ────

    public Map<String, Object> getConversionTracking(Long campaignId, Long studioUserId) {
        Map<String, Object> conversion = new LinkedHashMap<>();

        List<Campaign> studioCampaigns = campaignRepository.findByCreatedByIdOrderByCreatedAtDesc(studioUserId);
        long currentParticipants = entryRepository.countDistinctUsersByCampaignId(campaignId);

        List<Map<String, Object>> crossCampaign = new ArrayList<>();
        long totalOverlapFans = 0;

        for (Campaign other : studioCampaigns) {
            if (other.getId().equals(campaignId)) continue;
            long overlap = entryRepository.countOverlappingParticipants(campaignId, other.getId());
            if (overlap > 0) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("campaignId", other.getId());
                entry.put("campaignTitle", other.getTitle());
                entry.put("overlappingFans", overlap);
                entry.put("otherParticipants", entryRepository.countDistinctUsersByCampaignId(other.getId()));
                entry.put("conversionRate", currentParticipants > 0
                        ? Math.round((double) overlap / currentParticipants * 10000.0) / 100.0 : 0.0);
                crossCampaign.add(entry);
                totalOverlapFans = Math.max(totalOverlapFans, overlap);
            }
        }
        conversion.put("crossCampaignOverlap", crossCampaign);
        conversion.put("retentionRate", currentParticipants > 0
                ? Math.round((double) totalOverlapFans / currentParticipants * 10000.0) / 100.0 : 0.0);

        return conversion;
    }

    // ──── Campaign Comparison ────

    public Map<String, Object> getCampaignComparison(Long campaignId, Long studioUserId) {
        Map<String, Object> comparison = new LinkedHashMap<>();

        List<Campaign> allCampaigns = campaignRepository.findByCreatedByIdOrderByCreatedAtDesc(studioUserId);
        List<Campaign> others = allCampaigns.stream()
                .filter(c -> !c.getId().equals(campaignId)).toList();

        long currentEntries = entryRepository.sumAllEntriesByCampaignId(campaignId);
        long currentParticipants = entryRepository.countDistinctUsersByCampaignId(campaignId);

        comparison.put("currentEntries", currentEntries);
        comparison.put("currentParticipants", currentParticipants);

        if (!others.isEmpty()) {
            double avgEntries = others.stream()
                    .mapToLong(c -> entryRepository.sumAllEntriesByCampaignId(c.getId()))
                    .average().orElse(0.0);
            double avgParticipants = others.stream()
                    .mapToLong(c -> entryRepository.countDistinctUsersByCampaignId(c.getId()))
                    .average().orElse(0.0);

            comparison.put("avgEntries", Math.round(avgEntries * 100.0) / 100.0);
            comparison.put("avgParticipants", Math.round(avgParticipants * 100.0) / 100.0);
            comparison.put("entriesDelta", avgEntries > 0
                    ? Math.round((currentEntries - avgEntries) / avgEntries * 10000.0) / 100.0 : 0.0);
            comparison.put("participantsDelta", avgParticipants > 0
                    ? Math.round((currentParticipants - avgParticipants) / avgParticipants * 10000.0) / 100.0 : 0.0);

            List<Map<String, Object>> campaignList = new ArrayList<>();
            for (Campaign c : allCampaigns) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", c.getId());
                item.put("title", c.getTitle());
                item.put("status", c.getStatus().name());
                item.put("entries", entryRepository.sumAllEntriesByCampaignId(c.getId()));
                item.put("participants", entryRepository.countDistinctUsersByCampaignId(c.getId()));
                item.put("isCurrent", c.getId().equals(campaignId));
                campaignList.add(item);
            }
            comparison.put("campaigns", campaignList);
        }

        return comparison;
    }

    // ──── Social Amplification ────

    private Map<String, Object> computeSocialAmplification(Long campaignId,
                                                            Map<String, Long> actionCounts,
                                                            long uniqueParticipants) {
        Map<String, Object> social = new LinkedHashMap<>();

        long whatsapp = actionCounts.getOrDefault("SHARE_WHATSAPP", 0L);
        long instagram = actionCounts.getOrDefault("SHARE_INSTAGRAM", 0L);
        long twitter = actionCounts.getOrDefault("SHARE_TWITTER", 0L);
        long referrals = actionCounts.getOrDefault("REFER_FRIEND", 0L);

        social.put("whatsapp", whatsapp);
        social.put("instagram", instagram);
        social.put("twitter", twitter);
        social.put("referrals", referrals);
        social.put("total", whatsapp + instagram + twitter);

        long uniqueSharers = 0;
        try {
            uniqueSharers = entryRepository.countDistinctUsersByActionTypes(campaignId,
                    List.of(EntryActionType.SHARE_WHATSAPP, EntryActionType.SHARE_INSTAGRAM, EntryActionType.SHARE_TWITTER));
        } catch (Exception ignored) {}

        social.put("uniqueSharers", uniqueSharers);
        social.put("shareRate", uniqueParticipants > 0
                ? Math.round((double) uniqueSharers / uniqueParticipants * 10000.0) / 100.0 : 0.0);

        return social;
    }

    // ──── Demographics ────

    private Map<String, Object> computeDemographics(Long campaignId, long uniqueParticipants) {
        Map<String, Object> demographics = new LinkedHashMap<>();

        // City breakdown
        List<Map<String, Object>> cities = new ArrayList<>();
        for (Object[] row : entryRepository.countParticipantsByCity(campaignId)) {
            Map<String, Object> city = new LinkedHashMap<>();
            city.put("city", row[0]);
            long count = ((Number) row[1]).longValue();
            city.put("count", count);
            city.put("percentage", uniqueParticipants > 0
                    ? Math.round((double) count / uniqueParticipants * 10000.0) / 100.0 : 0.0);
            cities.add(city);
        }
        demographics.put("cities", cities);

        // State breakdown
        List<Map<String, Object>> states = new ArrayList<>();
        for (Object[] row : entryRepository.countParticipantsByState(campaignId)) {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("state", row[0]);
            state.put("count", ((Number) row[1]).longValue());
            states.add(state);
        }
        demographics.put("states", states);

        // Gender breakdown
        Map<String, Long> genderMap = new LinkedHashMap<>();
        for (Object[] row : entryRepository.countParticipantsByGender(campaignId)) {
            genderMap.put((String) row[0], ((Number) row[1]).longValue());
        }
        demographics.put("gender", genderMap);

        // Age distribution
        demographics.put("ageGroups", computeAgeDistribution(campaignId));

        return demographics;
    }

    private Map<String, Long> computeAgeDistribution(Long campaignId) {
        List<Long> participantIds = entryRepository.findDistinctUserIdsByCampaignId(campaignId);
        Map<String, Long> ageGroups = new LinkedHashMap<>();
        ageGroups.put("13-17", 0L);
        ageGroups.put("18-24", 0L);
        ageGroups.put("25-34", 0L);
        ageGroups.put("35-44", 0L);
        ageGroups.put("45+", 0L);

        long unknown = 0;
        for (Long uid : participantIds) {
            User user = userRepository.findById(uid).orElse(null);
            if (user == null || user.getDateOfBirth() == null) {
                unknown++;
                continue;
            }
            int age = Period.between(user.getDateOfBirth(), LocalDate.now()).getYears();
            if (age < 18) ageGroups.merge("13-17", 1L, Long::sum);
            else if (age < 25) ageGroups.merge("18-24", 1L, Long::sum);
            else if (age < 35) ageGroups.merge("25-34", 1L, Long::sum);
            else if (age < 45) ageGroups.merge("35-44", 1L, Long::sum);
            else ageGroups.merge("45+", 1L, Long::sum);
        }
        if (unknown > 0) ageGroups.put("Unknown", unknown);
        return ageGroups;
    }

    // ──── Daily Time Series ────

    private Map<String, Object> computeDailyTimeSeries(Long campaignId) {
        Map<String, Object> daily = new LinkedHashMap<>();

        List<Map<String, Object>> entries = new ArrayList<>();
        for (Object[] row : entryRepository.countDailyEntries(campaignId)) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", row[0].toString());
            point.put("entries", ((Number) row[1]).longValue());
            entries.add(point);
        }
        daily.put("entries", entries);

        List<Map<String, Object>> participants = new ArrayList<>();
        for (Object[] row : entryRepository.countDailyParticipants(campaignId)) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", row[0].toString());
            point.put("participants", ((Number) row[1]).longValue());
            participants.add(point);
        }
        daily.put("participants", participants);

        List<Map<String, Object>> views = new ArrayList<>();
        for (Object[] row : viewRepository.countDailyViews(campaignId)) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", row[0].toString());
            point.put("views", ((Number) row[1]).longValue());
            views.add(point);
        }
        daily.put("views", views);

        return daily;
    }

    // ──── Hourly Distribution ────

    private List<Map<String, Object>> computeHourlyDistribution(Long campaignId) {
        List<Map<String, Object>> hourly = new ArrayList<>();
        Map<Integer, Long> hourMap = new LinkedHashMap<>();
        for (int i = 0; i < 24; i++) hourMap.put(i, 0L);

        for (Object[] row : entryRepository.countHourlyEntries(campaignId)) {
            int hour = ((Number) row[0]).intValue();
            long count = ((Number) row[1]).longValue();
            hourMap.put(hour, count);
        }

        for (Map.Entry<Integer, Long> e : hourMap.entrySet()) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("hour", e.getKey());
            point.put("label", formatHour(e.getKey()));
            point.put("entries", e.getValue());
            hourly.add(point);
        }
        return hourly;
    }

    // ──── Action Breakdown ────

    private List<Map<String, Object>> computeActionBreakdown(Long campaignId, Map<String, Long> actionCounts) {
        long totalActions = entryRepository.countByCampaignId(campaignId);

        Map<EntryActionType, Long> usersByAction = new LinkedHashMap<>();
        for (Object[] row : entryRepository.countDistinctUsersByActionType(campaignId)) {
            usersByAction.put((EntryActionType) row[0], ((Number) row[1]).longValue());
        }

        List<Map<String, Object>> breakdown = new ArrayList<>();
        for (Map.Entry<String, Long> entry : actionCounts.entrySet()) {
            EntryActionType type = EntryActionType.valueOf(entry.getKey());
            Map<String, Object> action = new LinkedHashMap<>();
            action.put("actionType", entry.getKey());
            action.put("count", entry.getValue());
            action.put("uniqueUsers", usersByAction.getOrDefault(type, 0L));
            action.put("percentage", totalActions > 0
                    ? Math.round((double) entry.getValue() / totalActions * 10000.0) / 100.0 : 0.0);
            breakdown.add(action);
        }

        breakdown.sort((a, b) -> Long.compare(
                ((Number) b.get("count")).longValue(),
                ((Number) a.get("count")).longValue()));
        return breakdown;
    }

    // ──── Top Fans ────

    private List<Map<String, Object>> computeTopFans(Long campaignId) {
        List<Long> participantIds = entryRepository.findDistinctUserIdsByCampaignId(campaignId);
        return participantIds.stream()
                .map(uid -> {
                    Map<String, Object> fan = new LinkedHashMap<>();
                    User user = userRepository.findById(uid).orElse(null);
                    fan.put("userId", uid);
                    fan.put("name", user != null ? user.getName() : "Unknown");
                    fan.put("city", user != null ? user.getCity() : null);
                    fan.put("entries", entryRepository.sumEntriesByCampaignAndUser(campaignId, uid));

                    List<CampaignEntry> userEntries = entryRepository.findByCampaignIdAndUserId(campaignId, uid);
                    long actionsCompleted = userEntries.stream().map(CampaignEntry::getActionType).distinct().count();
                    fan.put("actionsCompleted", actionsCompleted);
                    fan.put("hasShared", userEntries.stream()
                            .anyMatch(e -> e.getActionType().name().startsWith("SHARE_")));
                    fan.put("hasReferred", userEntries.stream()
                            .anyMatch(e -> e.getActionType() == EntryActionType.REFER_FRIEND));
                    return fan;
                })
                .sorted((a, b) -> Integer.compare(
                        ((Number) b.get("entries")).intValue(),
                        ((Number) a.get("entries")).intValue()))
                .limit(20)
                .toList();
    }

    // ──── Excel Export ────

    public byte[] exportToExcel(Long campaignId) throws IOException {
        Campaign campaign = campaignRepository.findById(campaignId).orElse(null);
        if (campaign == null) return new byte[0];

        Map<String, Object> analytics = getFullAnalytics(campaignId);

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            writeOverviewSheet(workbook, headerStyle, campaign, analytics);
            writeDailySheet(workbook, headerStyle, analytics);
            writeDemographicsSheet(workbook, headerStyle, analytics);
            writeTopFansSheet(workbook, headerStyle, analytics);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        }
    }

    @SuppressWarnings("unchecked")
    private void writeOverviewSheet(Workbook wb, CellStyle hdr, Campaign campaign, Map<String, Object> analytics) {
        Sheet sheet = wb.createSheet("Overview");
        int row = 0;

        Row titleRow = sheet.createRow(row++);
        Cell t = titleRow.createCell(0);
        t.setCellValue("Campaign: " + campaign.getTitle());
        t.setCellStyle(hdr);
        row++;

        Row h = sheet.createRow(row++);
        Cell h1 = h.createCell(0); h1.setCellValue("Metric"); h1.setCellStyle(hdr);
        Cell h2 = h.createCell(1); h2.setCellValue("Value"); h2.setCellStyle(hdr);

        String[][] metrics = {
                {"Total Entries", String.valueOf(analytics.get("totalEntries"))},
                {"Unique Participants", String.valueOf(analytics.get("uniqueParticipants"))},
                {"Total Views", String.valueOf(analytics.get("totalViews"))},
                {"Total Shares", String.valueOf(analytics.get("totalShares"))},
                {"Total Referrals", String.valueOf(analytics.get("totalReferrals"))},
                {"Viral Coefficient", String.valueOf(analytics.get("viralCoefficient"))},
                {"Conversion Rate (%)", String.valueOf(analytics.get("conversionRate"))},
                {"Avg Entries/User", String.valueOf(analytics.get("avgEntriesPerUser"))},
        };

        for (String[] m : metrics) {
            Row r = sheet.createRow(row++);
            r.createCell(0).setCellValue(m[0]);
            r.createCell(1).setCellValue(m[1]);
        }

        row++;
        Map<String, Object> social = (Map<String, Object>) analytics.get("socialAmplification");
        if (social != null) {
            Row sh = sheet.createRow(row++);
            Cell sc = sh.createCell(0); sc.setCellValue("Social Amplification"); sc.setCellStyle(hdr);

            String[][] platforms = {
                    {"WhatsApp", String.valueOf(social.get("whatsapp"))},
                    {"Instagram", String.valueOf(social.get("instagram"))},
                    {"Twitter/X", String.valueOf(social.get("twitter"))},
            };
            for (String[] p : platforms) {
                Row r = sheet.createRow(row++);
                r.createCell(0).setCellValue(p[0] + " Shares");
                r.createCell(1).setCellValue(p[1]);
            }
        }

        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
    }

    @SuppressWarnings("unchecked")
    private void writeDailySheet(Workbook wb, CellStyle hdr, Map<String, Object> analytics) {
        Sheet sheet = wb.createSheet("Daily Data");
        int row = 0;

        Row headerRow = sheet.createRow(row++);
        Cell c1 = headerRow.createCell(0); c1.setCellValue("Date"); c1.setCellStyle(hdr);
        Cell c2 = headerRow.createCell(1); c2.setCellValue("Entries"); c2.setCellStyle(hdr);

        Map<String, Object> dailyData = (Map<String, Object>) analytics.get("dailyData");
        if (dailyData != null) {
            List<Map<String, Object>> entries = (List<Map<String, Object>>) dailyData.get("entries");
            if (entries != null) {
                for (Map<String, Object> point : entries) {
                    Row r = sheet.createRow(row++);
                    r.createCell(0).setCellValue(String.valueOf(point.get("date")));
                    r.createCell(1).setCellValue(((Number) point.get("entries")).doubleValue());
                }
            }
        }

        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
    }

    @SuppressWarnings("unchecked")
    private void writeDemographicsSheet(Workbook wb, CellStyle hdr, Map<String, Object> analytics) {
        Sheet sheet = wb.createSheet("Demographics");
        int row = 0;

        Map<String, Object> demo = (Map<String, Object>) analytics.get("demographics");
        if (demo == null) return;

        // Cities
        Row ch = sheet.createRow(row++);
        ch.createCell(0).setCellValue("City Breakdown");
        ch.getCell(0).setCellStyle(hdr);

        Row cr = sheet.createRow(row++);
        Cell cc1 = cr.createCell(0); cc1.setCellValue("City"); cc1.setCellStyle(hdr);
        Cell cc2 = cr.createCell(1); cc2.setCellValue("Participants"); cc2.setCellStyle(hdr);

        List<Map<String, Object>> cities = (List<Map<String, Object>>) demo.get("cities");
        if (cities != null) {
            for (Map<String, Object> city : cities) {
                Row r = sheet.createRow(row++);
                r.createCell(0).setCellValue(String.valueOf(city.get("city")));
                r.createCell(1).setCellValue(((Number) city.get("count")).doubleValue());
            }
        }

        row++;
        Row gh = sheet.createRow(row++);
        gh.createCell(0).setCellValue("Gender Breakdown");
        gh.getCell(0).setCellStyle(hdr);

        Map<String, Long> gender = (Map<String, Long>) demo.get("gender");
        if (gender != null) {
            for (Map.Entry<String, Long> e : gender.entrySet()) {
                Row r = sheet.createRow(row++);
                r.createCell(0).setCellValue(e.getKey());
                r.createCell(1).setCellValue(e.getValue());
            }
        }

        row++;
        Row ah = sheet.createRow(row++);
        ah.createCell(0).setCellValue("Age Distribution");
        ah.getCell(0).setCellStyle(hdr);

        Map<String, Long> ageGroups = (Map<String, Long>) demo.get("ageGroups");
        if (ageGroups != null) {
            for (Map.Entry<String, Long> e : ageGroups.entrySet()) {
                Row r = sheet.createRow(row++);
                r.createCell(0).setCellValue(e.getKey());
                r.createCell(1).setCellValue(e.getValue());
            }
        }

        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
    }

    @SuppressWarnings("unchecked")
    private void writeTopFansSheet(Workbook wb, CellStyle hdr, Map<String, Object> analytics) {
        Sheet sheet = wb.createSheet("Top Fans");
        int row = 0;

        Row headerRow = sheet.createRow(row++);
        String[] headers = {"Rank", "Name", "City", "Entries", "Actions", "Shared", "Referred"};
        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(hdr);
        }

        List<Map<String, Object>> fans = (List<Map<String, Object>>) analytics.get("topFans");
        if (fans != null) {
            int rank = 1;
            for (Map<String, Object> fan : fans) {
                Row r = sheet.createRow(row++);
                r.createCell(0).setCellValue(rank++);
                r.createCell(1).setCellValue(String.valueOf(fan.get("name")));
                r.createCell(2).setCellValue(fan.get("city") != null ? String.valueOf(fan.get("city")) : "—");
                r.createCell(3).setCellValue(((Number) fan.get("entries")).doubleValue());
                r.createCell(4).setCellValue(((Number) fan.get("actionsCompleted")).doubleValue());
                r.createCell(5).setCellValue(Boolean.TRUE.equals(fan.get("hasShared")) ? "Yes" : "No");
                r.createCell(6).setCellValue(Boolean.TRUE.equals(fan.get("hasReferred")) ? "Yes" : "No");
            }
        }

        for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
    }

    private String formatHour(int hour) {
        if (hour == 0) return "12 AM";
        if (hour < 12) return hour + " AM";
        if (hour == 12) return "12 PM";
        return (hour - 12) + " PM";
    }
}
