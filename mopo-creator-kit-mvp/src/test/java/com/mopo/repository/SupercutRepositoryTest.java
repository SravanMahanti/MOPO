package com.mopo.repository;

import com.mopo.entity.Promotion;
import com.mopo.entity.Supercut;
import com.mopo.entity.SupercutStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SupercutRepositoryTest {

    @Autowired
    private SupercutRepository supercutRepository;

    @Autowired
    private PromotionRepository promotionRepository;

    private Promotion testPromotion;

    @BeforeEach
    void setUp() {
        supercutRepository.deleteAll();
        promotionRepository.deleteAll();
        
        testPromotion = promotionRepository.save(new Promotion("Test Movie", "Description", "/img/test.jpg", "https://example.com/video.mp4"));
    }

    @Test
    void testSaveSupercut() {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        Supercut savedSupercut = supercutRepository.save(supercut);
        
        assertNotNull(savedSupercut.getId());
        assertEquals("Test Supercut", savedSupercut.getTitle());
        assertEquals(SupercutStatus.PENDING, savedSupercut.getStatus());
    }

    @Test
    void testFindById() {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        Supercut savedSupercut = supercutRepository.save(supercut);

        Optional<Supercut> found = supercutRepository.findById(savedSupercut.getId());
        
        assertTrue(found.isPresent());
        assertEquals("Test Supercut", found.get().getTitle());
    }

    @Test
    void testFindByIdNotFound() {
        Optional<Supercut> found = supercutRepository.findById(999L);
        assertFalse(found.isPresent());
    }

    @Test
    void testFindByPromotion() {
        Supercut supercut1 = new Supercut("Supercut 1", "https://example.com/video1.mp4", 0, 30);
        supercut1.setPromotion(testPromotion);
        supercutRepository.save(supercut1);

        Supercut supercut2 = new Supercut("Supercut 2", "https://example.com/video2.mp4", 0, 45);
        supercut2.setPromotion(testPromotion);
        supercutRepository.save(supercut2);

        List<Supercut> found = supercutRepository.findByPromotion(testPromotion);
        
        assertEquals(2, found.size());
    }

    @Test
    void testFindByStatus() {
        Supercut pending = new Supercut("Pending", "https://example.com/pending.mp4", 0, 30);
        pending.setStatus(SupercutStatus.PENDING);
        supercutRepository.save(pending);

        Supercut ready = new Supercut("Ready", "https://example.com/ready.mp4", 0, 30);
        ready.setStatus(SupercutStatus.READY);
        supercutRepository.save(ready);

        Supercut failed = new Supercut("Failed", "https://example.com/failed.mp4", 0, 30);
        failed.setStatus(SupercutStatus.FAILED);
        supercutRepository.save(failed);

        List<Supercut> pendingSupercuts = supercutRepository.findByStatus(SupercutStatus.PENDING);
        List<Supercut> readySupercuts = supercutRepository.findByStatus(SupercutStatus.READY);
        List<Supercut> failedSupercuts = supercutRepository.findByStatus(SupercutStatus.FAILED);

        assertEquals(1, pendingSupercuts.size());
        assertEquals(1, readySupercuts.size());
        assertEquals(1, failedSupercuts.size());
    }

    @Test
    void testFindByPromotionIdOrderByCreatedAtDesc() {
        Supercut supercut1 = new Supercut("Supercut 1", "https://example.com/video1.mp4", 0, 30);
        supercut1.setPromotion(testPromotion);
        supercutRepository.save(supercut1);

        Supercut supercut2 = new Supercut("Supercut 2", "https://example.com/video2.mp4", 0, 45);
        supercut2.setPromotion(testPromotion);
        supercutRepository.save(supercut2);

        List<Supercut> found = supercutRepository.findByPromotionIdOrderByCreatedAtDesc(testPromotion.getId());
        
        assertEquals(2, found.size());
    }

    @Test
    void testDeleteSupercut() {
        Supercut supercut = new Supercut("Test Supercut", "https://example.com/video.mp4", 0, 30);
        Supercut savedSupercut = supercutRepository.save(supercut);
        Long supercutId = savedSupercut.getId();

        supercutRepository.deleteById(supercutId);

        assertFalse(supercutRepository.findById(supercutId).isPresent());
    }

    @Test
    void testFindAll() {
        supercutRepository.save(new Supercut("Supercut 1", "https://example.com/video1.mp4", 0, 30));
        supercutRepository.save(new Supercut("Supercut 2", "https://example.com/video2.mp4", 0, 45));
        supercutRepository.save(new Supercut("Supercut 3", "https://example.com/video3.mp4", 10, 60));

        List<Supercut> allSupercuts = supercutRepository.findAll();
        assertEquals(3, allSupercuts.size());
    }

    @Test
    void testUpdateSupercut() {
        Supercut supercut = new Supercut("Original Title", "https://example.com/video.mp4", 0, 30);
        Supercut savedSupercut = supercutRepository.save(supercut);

        savedSupercut.setTitle("Updated Title");
        savedSupercut.setStatus(SupercutStatus.READY);
        savedSupercut.setProcessedVideoUrl("/tmp/processed.mp4");
        Supercut updatedSupercut = supercutRepository.save(savedSupercut);

        assertEquals("Updated Title", updatedSupercut.getTitle());
        assertEquals(SupercutStatus.READY, updatedSupercut.getStatus());
        assertEquals("/tmp/processed.mp4", updatedSupercut.getProcessedVideoUrl());
    }

    @Test
    void testCount() {
        assertEquals(0, supercutRepository.count());

        supercutRepository.save(new Supercut("Supercut 1", "https://example.com/video1.mp4", 0, 30));
        supercutRepository.save(new Supercut("Supercut 2", "https://example.com/video2.mp4", 0, 45));

        assertEquals(2, supercutRepository.count());
    }
}
