package com.mopo.service;

import com.mopo.entity.DmcaAuthorization;
import com.mopo.repository.DmcaAuthorizationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class DmcaAuthorizationService {

    private static final Logger logger = LoggerFactory.getLogger(DmcaAuthorizationService.class);

    private final DmcaAuthorizationRepository authorizationRepository;

    public DmcaAuthorizationService(DmcaAuthorizationRepository authorizationRepository) {
        this.authorizationRepository = authorizationRepository;
    }

    @Transactional
    public DmcaAuthorization createAuthorization(
            Long userId,
            Long movieId,
            String copyrightOwnerName,
            String copyrightOwnerEmail,
            String copyrightRegistrationNumber,
            String digitalSignature,
            String ipAddress) {

        DmcaAuthorization authorization = new DmcaAuthorization();
        authorization.setUserId(userId);
        authorization.setMovieId(movieId);
        authorization.setCopyrightOwnerName(copyrightOwnerName);
        authorization.setCopyrightOwnerEmail(copyrightOwnerEmail);
        authorization.setCopyrightRegistrationNumber(copyrightRegistrationNumber);
        authorization.setDigitalSignature(digitalSignature);
        authorization.setIpAddress(ipAddress);
        authorization.setAuthorizationDate(LocalDateTime.now());
        authorization.setIsActive(true);
        authorization.setStatus("ACTIVE");
        authorization.setCreatedAt(LocalDateTime.now());
        authorization.setUpdatedAt(LocalDateTime.now());

        DmcaAuthorization saved = authorizationRepository.save(authorization);
        logger.info("Created DMCA authorization for user {} movie {} with id {}", userId, movieId, saved.getId());
        return saved;
    }

    @Transactional
    public void revokeAuthorization(Long authId, Long userId) {
        Optional<DmcaAuthorization> opt = authorizationRepository.findById(authId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to revoke non-existent authorization {}", authId);
            return;
        }

        DmcaAuthorization auth = opt.get();
        if (!auth.getUserId().equals(userId)) {
            logger.warn("User {} attempted to revoke authorization {} owned by {}", userId, authId, auth.getUserId());
            return;
        }

        auth.setIsActive(false);
        auth.setStatus("REVOKED");
        auth.setUpdatedAt(LocalDateTime.now());
        authorizationRepository.save(auth);
        logger.info("Revoked authorization {} for user {}", authId, userId);
    }

    public List<DmcaAuthorization> getActiveAuthorizations(Long userId) {
        return authorizationRepository.findByUserIdAndIsActiveTrue(userId);
    }

    public boolean isAuthorizedForMovie(Long userId, Long movieId) {
        return authorizationRepository.isUserAuthorizedForMovie(userId, movieId);
    }

    public Optional<DmcaAuthorization> getAuthorizationById(Long authId) {
        return authorizationRepository.findById(authId);
    }

    public String generateAuthorizationText(String copyrightOwnerName) {
        return String.format("""
            DIGITAL MILLENNIUM COPYRIGHT ACT (DMCA)
            NOTICE OF AUTHORIZATION FOR TAKEDOWN SERVICES

            I, %s, the copyright owner or authorized representative of the copyright owner, hereby authorize MOPO Platform ("Authorized Agent") to act on my behalf in submitting Digital Millennium Copyright Act (DMCA) takedown notices to service providers and hosting companies.

            This authorization grants MOPO Platform the right to:
            1. Search for and identify infringing copies of my copyrighted works
            2. Prepare and submit DMCA takedown notices on my behalf
            3. Monitor the status and effectiveness of takedown requests
            4. Communicate with service providers regarding content removal
            5. Escalate matters to legal counsel when necessary

            This authorization shall remain valid until revoked in writing by the undersigned. The undersigned warrants that:
            - I am the copyright owner or authorized representative
            - I have the authority to grant this authorization
            - The information provided is accurate and truthful
            - I understand the legal implications of DMCA takedown notices

            I declare under penalty of perjury that the above information is true and correct.

            Signature: %s
            Date: %s
            """, copyrightOwnerName, copyrightOwnerName, LocalDateTime.now());
    }
}
