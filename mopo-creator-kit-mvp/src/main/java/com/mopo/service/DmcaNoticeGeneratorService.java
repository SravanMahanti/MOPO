package com.mopo.service;

import com.mopo.entity.DmcaAuthorization;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URL;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
public class DmcaNoticeGeneratorService {

    private static final Logger logger = LoggerFactory.getLogger(DmcaNoticeGeneratorService.class);

    // Known hosting provider abuse email addresses
    private static final Map<String, String> KNOWN_ABUSE_EMAILS = Map.ofEntries(
        Map.entry("youtube.com", "copyright@youtube.com"),
        Map.entry("facebook.com", "ip@fb.com"),
        Map.entry("instagram.com", "ip@fb.com"),
        Map.entry("twitter.com", "copyright@twitter.com"),
        Map.entry("x.com", "copyright@twitter.com"),
        Map.entry("dailymotion.com", "notifications@dailymotion.com"),
        Map.entry("vimeo.com", "dmca@vimeo.com"),
        Map.entry("reddit.com", "copyright@reddit.com"),
        Map.entry("mega.nz", "abuse@mega.nz"),
        Map.entry("mediafire.com", "abuse@mediafire.com"),
        Map.entry("rapidgator.net", "abuse@rapidgator.net"),
        Map.entry("1fichier.com", "abuse@1fichier.com"),
        Map.entry("ok.ru", "abuse@ok.ru"),
        Map.entry("yandex.com", "copyright@yandex.ru"),
        Map.entry("mail.ru", "abuse@mail.ru"),
        Map.entry("putlocker.com", "abuse@putlocker.com"),
        Map.entry("123movies.com", "abuse@123movies.com"),
        Map.entry("fmovies.to", "abuse@fmovies.to"),
        Map.entry("piratebay.org", "abuse@piratebay.org"),
        Map.entry("1337x.to", "abuse@1337x.to")
    );

    public String generateDmcaNotice(DmcaAuthorization authorization, String infringingUrl, String movieTitle) {
        String hostingProvider = extractHostingProvider(infringingUrl);

        return String.format("""
            DIGITAL MILLENNIUM COPYRIGHT ACT
            NOTICE OF COPYRIGHT INFRINGEMENT AND TAKEDOWN REQUEST

            TO THE SERVICE PROVIDER:
            Name: %s
            Designated Agent: %s

            FROM THE COPYRIGHT OWNER:
            Name: %s
            Email: %s
            Address: Copyright Owner, %s

            IDENTIFICATION OF COPYRIGHTED WORK:
            Title: %s
            Type: Motion Picture/Film
            Copyright Registration Number: %s
            Date of Creation: Upon production and release

            IDENTIFICATION OF INFRINGING MATERIAL:
            The following URL contains unauthorized copies of the above-referenced copyrighted work:
            URL: %s

            TYPE OF INFRINGING CONTENT:
            - Streaming without authorization
            - Distribution without license
            - Public performance without permission
            - Reproduction without consent

            STATEMENT OF GOOD FAITH BELIEF:
            I have a good faith belief that the use of the material described above is not authorized by the copyright owner, its agent, or the law. I am not aware of any lawful basis for the use, including fair use under copyright law.

            STATEMENT OF ACCURACY:
            I declare under penalty of perjury that:
            1. I am the owner, or an authorized representative, of the exclusive right(s) in the copyrighted work
            2. The information in this notice is accurate
            3. I have a good faith belief that the use described is not authorized

            CONTACT INFORMATION:
            Name: %s
            Email: %s
            Date: %s

            AUTHORIZED REPRESENTATIVE:
            Name: MOPO Platform - Takedown Services
            Email: takedowns@mopo.com

            I hereby request that you immediately:
            1. Remove or disable access to the infringing content at the URL above
            2. Notify the user/account holder of the takedown
            3. Preserve evidence of the infringement
            4. Confirm removal within 10 business days

            Failure to comply may result in legal action and damages.

            Respectfully submitted,
            %s
            Signature under penalty of perjury
            """,
            hostingProvider,
            "Designated Copyright Agent",
            authorization.getCopyrightOwnerName(),
            authorization.getCopyrightOwnerEmail(),
            authorization.getCopyrightOwnerName(),
            movieTitle,
            authorization.getCopyrightRegistrationNumber() != null ? authorization.getCopyrightRegistrationNumber() : "N/A",
            infringingUrl,
            authorization.getCopyrightOwnerName(),
            authorization.getCopyrightOwnerEmail(),
            LocalDateTime.now(),
            authorization.getCopyrightOwnerName()
        );
    }

    public String generateEuDsaNotice(DmcaAuthorization authorization, String infringingUrl, String movieTitle) {
        String hostingProvider = extractHostingProvider(infringingUrl);

        return String.format("""
            EUROPEAN DIGITAL SERVICES ACT (DSA)
            NOTICE OF ILLEGAL CONTENT & TAKEDOWN REQUEST

            TO: %s
            Online Service Provider

            FROM: %s
            Copyright Owner/Rights Holder

            SUFFICIENTLY SUBSTANTIATED EXPLANATION:
            This notice constitutes a sufficiently substantiated legal complaint regarding copyrighted content made available without authorization on the above-referenced online service.

            IDENTIFICATION OF CONTENT:
            Work Title: %s
            Type: Audiovisual Content (Motion Picture)
            Copyright Owner: %s
            Registration: %s

            CLEAR INDICATION OF LOCATION:
            The infringing content is located at:
            URL: %s

            Platform: %s
            Date of Discovery: %s

            LEGAL BASIS:
            This notice is submitted under:
            - European Digital Services Act (DSA) Article 24
            - Directive 2001/29/EC (Copyright Directive)
            - National copyright laws of EU Member States

            STATEMENT OF GOOD FAITH:
            The undersigned hereby certifies:
            1. I am authorized to act on behalf of the copyright owner
            2. The information provided is accurate and truthful
            3. I have conducted a reasonable investigation
            4. The use is not authorized by any license or agreement
            5. This notice is not frivolous or abusive

            REMEDIAL ACTION REQUESTED:
            We request that you:
            1. Immediately remove or disable access to the infringing content
            2. Preserve evidence for potential legal proceedings
            3. Notify the content uploader of this removal
            4. Confirm compliance within 10 calendar days
            5. Provide information about any previous notices regarding this URL

            SUBMITTER INFORMATION:
            Name: %s
            Email: %s
            Phone: [Contact if available]
            Jurisdiction: [EU Member State]

            Date Submitted: %s

            This is an official notice under EU law. Failure to comply may result in:
            - Platform liability under DSA Article 17
            - Administrative fines up to 6%% of annual turnover
            - Civil litigation for damages
            - Criminal prosecution where applicable

            Respectfully submitted,
            %s
            """,
            hostingProvider,
            authorization.getCopyrightOwnerName(),
            movieTitle,
            authorization.getCopyrightOwnerName(),
            authorization.getCopyrightRegistrationNumber() != null ? authorization.getCopyrightRegistrationNumber() : "N/A",
            infringingUrl,
            hostingProvider,
            LocalDateTime.now(),
            authorization.getCopyrightOwnerName(),
            authorization.getCopyrightOwnerEmail(),
            LocalDateTime.now(),
            authorization.getCopyrightOwnerName()
        );
    }

    public String generateGoogleRemovalRequest(DmcaAuthorization authorization, String infringingUrl, String movieTitle) {
        return String.format("""
            GOOGLE DMCA REMOVAL REQUEST

            Copyright Work: %s
            Copyright Owner: %s
            Infringing URL: %s

            Notification Type: DMCA Takedown - Pirated Content

            I, %s, declare under penalty of perjury that:
            1. I am authorized to represent the copyright owner
            2. The URL above contains unauthorized copies of the work
            3. I have a good faith belief in the infringement
            4. The information is accurate

            This request is submitted through the MOPO Platform takedown service.

            Submitted: %s
            """,
            movieTitle,
            authorization.getCopyrightOwnerName(),
            infringingUrl,
            authorization.getCopyrightOwnerName(),
            LocalDateTime.now()
        );
    }

    public String generateIspBlockingRequest(DmcaAuthorization authorization, String infringingUrl, String movieTitle, String country) {
        return String.format("""
            ISP BLOCKING REQUEST
            Jurisdiction: %s

            Copyright Work: %s
            Copyright Owner: %s
            Infringing URL: %s

            Request Type: Court-ordered ISP blocking
            Basis: Copyright infringement

            I, %s, certify that:
            1. I am authorized to represent the copyright owner
            2. The URL contains unauthorized copies
            3. Blocking is necessary to prevent further infringement
            4. All information is accurate and truthful

            This request is submitted in accordance with local copyright law and is intended to be forwarded to relevant ISPs and regulatory authorities.

            Submitted: %s
            """,
            country,
            movieTitle,
            authorization.getCopyrightOwnerName(),
            infringingUrl,
            authorization.getCopyrightOwnerName(),
            LocalDateTime.now()
        );
    }

    public String extractHostingProvider(String url) {
        try {
            URL urlObj = new URL(url);
            String host = urlObj.getHost();

            // Remove www. prefix if present
            if (host.startsWith("www.")) {
                host = host.substring(4);
            }

            return host;
        } catch (Exception e) {
            logger.warn("Failed to extract hosting provider from URL: {}", url);
            return "Unknown Host";
        }
    }

    public String getKnownAbuseEmail(String domain) {
        if (domain == null || domain.isEmpty()) {
            return null;
        }

        String normalizedDomain = domain.toLowerCase()
            .replace("www.", "")
            .trim();

        // Exact match first
        if (KNOWN_ABUSE_EMAILS.containsKey(normalizedDomain)) {
            return KNOWN_ABUSE_EMAILS.get(normalizedDomain);
        }

        // Partial match for common domains
        for (Map.Entry<String, String> entry : KNOWN_ABUSE_EMAILS.entrySet()) {
            if (normalizedDomain.contains(entry.getKey())) {
                return entry.getValue();
            }
        }

        // Default pattern: abuse@domain.tld
        return "abuse@" + normalizedDomain;
    }
}
