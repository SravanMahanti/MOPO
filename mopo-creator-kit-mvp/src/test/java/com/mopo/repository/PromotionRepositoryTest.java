package com.mopo.repository;

import com.mopo.entity.Promotion;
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
class PromotionRepositoryTest {

    @Autowired
    private PromotionRepository promotionRepository;

    @BeforeEach
    void setUp() {
        promotionRepository.deleteAll();
    }

    @Test
    void testSavePromotion() {
        Promotion promotion = new Promotion("Test Movie", "Test Description", "/img/test.jpg");
        Promotion savedPromotion = promotionRepository.save(promotion);
        
        assertNotNull(savedPromotion.getId());
        assertEquals("Test Movie", savedPromotion.getTitle());
        assertEquals("Test Description", savedPromotion.getDescription());
        assertEquals("/img/test.jpg", savedPromotion.getImageUrl());
    }

    @Test
    void testFindById() {
        Promotion promotion = new Promotion("Test Movie", "Test Description", "/img/test.jpg");
        Promotion savedPromotion = promotionRepository.save(promotion);

        Optional<Promotion> found = promotionRepository.findById(savedPromotion.getId());
        
        assertTrue(found.isPresent());
        assertEquals("Test Movie", found.get().getTitle());
    }

    @Test
    void testFindByIdNotFound() {
        Optional<Promotion> found = promotionRepository.findById(999L);
        assertFalse(found.isPresent());
    }

    @Test
    void testFindAll() {
        promotionRepository.save(new Promotion("Movie 1", "Description 1", "/img/movie1.jpg"));
        promotionRepository.save(new Promotion("Movie 2", "Description 2", "/img/movie2.jpg"));
        promotionRepository.save(new Promotion("Movie 3", "Description 3", "/img/movie3.jpg"));

        List<Promotion> promotions = promotionRepository.findAll();
        assertEquals(3, promotions.size());
    }

    @Test
    void testUpdatePromotion() {
        Promotion promotion = new Promotion("Original Title", "Original Description", "/img/original.jpg");
        Promotion savedPromotion = promotionRepository.save(promotion);

        savedPromotion.setTitle("Updated Title");
        savedPromotion.setDescription("Updated Description");
        savedPromotion.setImageUrl("/img/updated.jpg");
        Promotion updatedPromotion = promotionRepository.save(savedPromotion);

        assertEquals("Updated Title", updatedPromotion.getTitle());
        assertEquals("Updated Description", updatedPromotion.getDescription());
        assertEquals("/img/updated.jpg", updatedPromotion.getImageUrl());
        assertEquals(savedPromotion.getId(), updatedPromotion.getId());
    }

    @Test
    void testDeletePromotion() {
        Promotion promotion = new Promotion("Test Movie", "Test Description", "/img/test.jpg");
        Promotion savedPromotion = promotionRepository.save(promotion);
        Long promotionId = savedPromotion.getId();

        promotionRepository.deleteById(promotionId);

        assertFalse(promotionRepository.findById(promotionId).isPresent());
    }

    @Test
    void testCount() {
        assertEquals(0, promotionRepository.count());

        promotionRepository.save(new Promotion("Movie 1", "Description 1", "/img/movie1.jpg"));
        promotionRepository.save(new Promotion("Movie 2", "Description 2", "/img/movie2.jpg"));

        assertEquals(2, promotionRepository.count());
    }

    @Test
    void testSavePromotionWithNullImageUrl() {
        Promotion promotion = new Promotion("Movie Without Image", "Description", null);
        Promotion savedPromotion = promotionRepository.save(promotion);
        
        assertNotNull(savedPromotion.getId());
        assertNull(savedPromotion.getImageUrl());
    }

    @Test
    void testSavePromotionWithEmptyImageUrl() {
        Promotion promotion = new Promotion("Movie With Empty Image", "Description", "");
        Promotion savedPromotion = promotionRepository.save(promotion);
        
        assertNotNull(savedPromotion.getId());
        assertEquals("", savedPromotion.getImageUrl());
    }
}
