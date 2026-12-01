package com.mopo.service;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CustomUserDetailsService customUserDetailsService;

    private User b2bUser;
    private User b2cUser;

    @BeforeEach
    void setUp() {
        b2bUser = new User("Studio Admin", "studio@mopo.com", "encodedPassword", UserRole.B2B_USER, "Warner Bros");
        b2cUser = new User("Fan User", "fan@mopo.com", "encodedPassword", UserRole.B2C_USER, null);
    }

    @Test
    void testLoadUserByUsernameForB2BUser() {
        when(userRepository.findByEmailIgnoreCase("studio@mopo.com")).thenReturn(Optional.of(b2bUser));

        UserDetails userDetails = customUserDetailsService.loadUserByUsername("studio@mopo.com");

        assertNotNull(userDetails);
        assertEquals("studio@mopo.com", userDetails.getUsername());
        assertEquals("encodedPassword", userDetails.getPassword());
        assertTrue(userDetails.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("ROLE_B2B_USER")));
    }

    @Test
    void testLoadUserByUsernameForB2CUser() {
        when(userRepository.findByEmailIgnoreCase("fan@mopo.com")).thenReturn(Optional.of(b2cUser));

        UserDetails userDetails = customUserDetailsService.loadUserByUsername("fan@mopo.com");

        assertNotNull(userDetails);
        assertEquals("fan@mopo.com", userDetails.getUsername());
        assertEquals("encodedPassword", userDetails.getPassword());
        assertTrue(userDetails.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("ROLE_B2C_USER")));
    }

    @Test
    void testLoadUserByUsernameNotFound() {
        when(userRepository.findByEmailIgnoreCase("nonexistent@example.com")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> 
            customUserDetailsService.loadUserByUsername("nonexistent@example.com")
        );
    }

    @Test
    void testLoadUserByUsernameForGoogleUserWithNullPassword() {
        // Phase 1: Google users have a null password. Spring's User constructor
        // rejects null passwords, so the service must substitute "" — otherwise
        // every cookie-authenticated request for a Google user fails in the
        // JwtAuthenticationFilter (which loads UserDetails for the token subject).
        User googleUser = new User("Google Fan", "googlefan@example.com", null, UserRole.B2C_USER);
        googleUser.setProvider("GOOGLE");
        when(userRepository.findByEmailIgnoreCase("googlefan@example.com")).thenReturn(Optional.of(googleUser));

        UserDetails userDetails = customUserDetailsService.loadUserByUsername("googlefan@example.com");

        assertNotNull(userDetails);
        assertEquals("googlefan@example.com", userDetails.getUsername());
        assertEquals("", userDetails.getPassword());
        assertTrue(userDetails.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("ROLE_B2C_USER")));
    }

    @Test
    void testLoadUserByUsernameExceptionMessage() {
        when(userRepository.findByEmailIgnoreCase("nonexistent@example.com")).thenReturn(Optional.empty());

        UsernameNotFoundException exception = assertThrows(UsernameNotFoundException.class, () -> 
            customUserDetailsService.loadUserByUsername("nonexistent@example.com")
        );

        assertEquals("User not found with email: nonexistent@example.com", exception.getMessage());
    }

    @Test
    void testUserHasSingleAuthority() {
        when(userRepository.findByEmailIgnoreCase("studio@mopo.com")).thenReturn(Optional.of(b2bUser));

        UserDetails userDetails = customUserDetailsService.loadUserByUsername("studio@mopo.com");

        assertEquals(1, userDetails.getAuthorities().size());
    }
}
