package com.mopo.service;

import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collections;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        if (email == null || email.isBlank()) {
            throw new UsernameNotFoundException("Email is required");
        }
        String trimmed = email.trim();
        User user = userRepository.findByEmailIgnoreCase(trimmed)
            .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + trimmed));

        return new org.springframework.security.core.userdetails.User(
            user.getEmail(),
            // Google users have no password (null). Spring's User constructor rejects
            // a null password, so use "" — authentication never checks this value
            // for cookie-authenticated requests (the JWT already proved identity).
            user.getPassword() == null ? "" : user.getPassword(),
            Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }
}
