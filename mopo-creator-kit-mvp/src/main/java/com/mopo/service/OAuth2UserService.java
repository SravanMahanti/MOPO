package com.mopo.service;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;

@Service
public class OAuth2UserService extends DefaultOAuth2UserService {

    private static final Logger log = LoggerFactory.getLogger(OAuth2UserService.class);

    @Autowired
    private UserRepository userRepository;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);

        try {
            return processOAuth2User(userRequest, oAuth2User);
        } catch (Exception e) {
            log.error("Error processing OAuth2 user: {}", e.getMessage());
            throw new OAuth2AuthenticationException(new OAuth2Error("oauth2_error", e.getMessage(), null), e);
        }
    }

    /**
     * Process OAuth2 user data and find or create User entity.
     */
    private OAuth2User processOAuth2User(OAuth2UserRequest userRequest, OAuth2User oAuth2User) {
        String registrationId = userRequest.getClientRegistration().getRegistrationId();
        Map<String, Object> attributes = oAuth2User.getAttributes();

        String email = (String) attributes.get("email");
        String name = (String) attributes.get("name");
        String providerId = (String) attributes.get("sub");

        if (email == null) {
            throw new IllegalArgumentException("Email not provided by OAuth2 provider");
        }

        User user = findOrCreateUser(email, name, registrationId, providerId);

        return oAuth2User;
    }

    /**
     * Find existing user or create new one.
     */
    private User findOrCreateUser(String email, String name, String provider, String providerId) {
        Optional<User> existingUser = userRepository.findByEmail(email);

        if (existingUser.isPresent()) {
            User user = existingUser.get();
            // Link OAuth provider if not already linked
            if (user.getProvider() == null) {
                user.setProvider(provider);
                user.setProviderId(providerId);
                userRepository.save(user);
                log.info("Linked OAuth provider {} to existing user {}", provider, email);
            }
            return user;
        }

        // Create new user
        User newUser = new User();
        newUser.setEmail(email);
        newUser.setName(name != null ? name : email.split("@")[0]);
        newUser.setRole(UserRole.B2C_USER); // Default to B2C user
        newUser.setProvider(provider);
        newUser.setProviderId(providerId);
        newUser.setPassword(null); // OAuth users don't have passwords

        User saved = userRepository.save(newUser);
        log.info("Created new user via OAuth provider {}: {}", provider, email);

        return saved;
    }
}
