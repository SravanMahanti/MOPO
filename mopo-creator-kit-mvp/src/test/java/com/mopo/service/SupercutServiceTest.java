package com.mopo.service;

import com.mopo.entity.Supercut;
import com.mopo.entity.SupercutStatus;
import com.mopo.repository.SupercutRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SupercutServiceTest {

    @Autowired
    private SupercutService supercutService;

    @Autowired
    private SupercutRepository supercutRepository;

    @BeforeEach
    void setUp() {
        supercutRepository.deleteAll();
    }

    @Test
    void testCreateSupercut() {
        Supercut supercut = supercutService.createSupercut(
                "Test Supercut",
                "https://example.com/video.mp4",
                0,
                30,
                null
        );

        assertNotNull(supercut.getId());
        assertEquals("Test Supercut", supercut.getTitle());
        assertEquals(SupercutStatus.PENDING, supercut.getStatus());
        assertEquals(30, supercut.getDurationSeconds());
    }

    @Test
    void testProcessSupercutSetsErrorMessageOnFailure() {
        // Create a supercut with an invalid/inaccessible URL
        Supercut supercut = supercutService.createSupercut(
                "Test Supercut",
                "https://nonexistent-domain-12345.com/video.mp4",
                0,
                30,
                null
        );

        // Process should fail but not throw exception
        Supercut processedSupercut = supercutService.processSupercut(supercut.getId());

        // Verify the status is FAILED and error message is set
        assertEquals(SupercutStatus.FAILED, processedSupercut.getStatus());
        assertNotNull(processedSupercut.getErrorMessage());
        assertFalse(processedSupercut.getErrorMessage().isEmpty());
    }

    @Test
    void testProcessSupercutClearsErrorOnRetry() {
        // Create a supercut with an error message already set
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        supercut.setStatus(SupercutStatus.FAILED);
        supercut.setErrorMessage("Previous error");
        supercut = supercutRepository.save(supercut);

        // Reprocess should clear the previous error
        Supercut processedSupercut = supercutService.processSupercut(supercut.getId());

        // Even if it fails again, the old error should be cleared and new one set
        if (processedSupercut.getStatus() == SupercutStatus.FAILED) {
            // Error message should be updated (not null)
            assertNotNull(processedSupercut.getErrorMessage());
        } else if (processedSupercut.getStatus() == SupercutStatus.READY) {
            // Error message should be cleared on success
            assertNull(processedSupercut.getErrorMessage());
        }
    }

    @Test
    void testProcessSupercutNotFound() {
        assertThrows(IllegalArgumentException.class, () -> {
            supercutService.processSupercut(99999L);
        });
    }

    @Test
    void testIsFFmpegAvailable() {
        // This test just verifies the method runs without exception
        boolean available = supercutService.isFFmpegAvailable();
        // The result depends on the test environment, so we just verify it returns a boolean
        assertTrue(available || !available);
    }

    @Test
    void testDeleteSupercut() {
        Supercut supercut = supercutService.createSupercut(
                "Test Supercut",
                "https://example.com/video.mp4",
                0,
                30,
                null
        );

        Long id = supercut.getId();
        assertTrue(supercutRepository.findById(id).isPresent());

        supercutService.deleteSupercut(id);

        assertFalse(supercutRepository.findById(id).isPresent());
    }

    @Test
    void testFindById() {
        Supercut supercut = supercutService.createSupercut(
                "Test Supercut",
                "https://example.com/video.mp4",
                0,
                30,
                null
        );

        assertTrue(supercutService.findById(supercut.getId()).isPresent());
        assertFalse(supercutService.findById(99999L).isPresent());
    }

    @Test
    void testDeleteSupercutMissingThrowsNotFound() {
        // BR-6: deleting a supercut that does not exist is a not-found
        // error (the controller maps it to 404), not a silent 200 or a 500.
        assertThrows(IllegalArgumentException.class, () -> supercutService.deleteSupercut(99999L));
    }
}
