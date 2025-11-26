package com.mopo.repository;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }

    @Test
    void testSaveUser() {
        User user = new User("Test User", "test@example.com", "password", UserRole.B2C_USER);
        User savedUser = userRepository.save(user);
        
        assertNotNull(savedUser.getId());
        assertEquals("Test User", savedUser.getName());
        assertEquals("test@example.com", savedUser.getEmail());
    }

    @Test
    void testFindByEmail() {
        User user = new User("Test User", "test@example.com", "password", UserRole.B2C_USER);
        userRepository.save(user);

        Optional<User> found = userRepository.findByEmail("test@example.com");
        
        assertTrue(found.isPresent());
        assertEquals("Test User", found.get().getName());
    }

    @Test
    void testFindByEmailNotFound() {
        Optional<User> found = userRepository.findByEmail("nonexistent@example.com");
        assertFalse(found.isPresent());
    }

    @Test
    void testExistsByEmailTrue() {
        User user = new User("Test User", "test@example.com", "password", UserRole.B2C_USER);
        userRepository.save(user);

        assertTrue(userRepository.existsByEmail("test@example.com"));
    }

    @Test
    void testExistsByEmailFalse() {
        assertFalse(userRepository.existsByEmail("nonexistent@example.com"));
    }

    @Test
    void testSaveB2BUser() {
        User user = new User("Studio Admin", "studio@example.com", "password", UserRole.B2B_USER, "Warner Bros");
        User savedUser = userRepository.save(user);

        assertNotNull(savedUser.getId());
        assertEquals(UserRole.B2B_USER, savedUser.getRole());
        assertEquals("Warner Bros", savedUser.getCompanyName());
    }

    @Test
    void testSaveB2CUser() {
        User user = new User("Fan User", "fan@example.com", "password", UserRole.B2C_USER, null);
        User savedUser = userRepository.save(user);

        assertNotNull(savedUser.getId());
        assertEquals(UserRole.B2C_USER, savedUser.getRole());
        assertNull(savedUser.getCompanyName());
    }

    @Test
    void testUpdateUser() {
        User user = new User("Original Name", "test@example.com", "password", UserRole.B2C_USER);
        User savedUser = userRepository.save(user);

        savedUser.setName("Updated Name");
        User updatedUser = userRepository.save(savedUser);

        assertEquals("Updated Name", updatedUser.getName());
        assertEquals(savedUser.getId(), updatedUser.getId());
    }

    @Test
    void testDeleteUser() {
        User user = new User("Test User", "test@example.com", "password", UserRole.B2C_USER);
        User savedUser = userRepository.save(user);
        Long userId = savedUser.getId();

        userRepository.deleteById(userId);

        assertFalse(userRepository.findById(userId).isPresent());
    }

    @Test
    void testFindAllUsers() {
        userRepository.save(new User("User 1", "user1@example.com", "pass1", UserRole.B2C_USER));
        userRepository.save(new User("User 2", "user2@example.com", "pass2", UserRole.B2B_USER, "Company"));

        assertEquals(2, userRepository.findAll().size());
    }
}
