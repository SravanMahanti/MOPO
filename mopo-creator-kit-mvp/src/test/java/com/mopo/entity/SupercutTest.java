package com.mopo.entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class SupercutTest {

    @Test
    void testDefaultConstructor() {
        Supercut supercut = new Supercut();
        
        assertNull(supercut.getId());
        assertNull(supercut.getTitle());
        assertNull(supercut.getSourceVideoUrl());
        assertNull(supercut.getProcessedVideoUrl());
        assertNull(supercut.getStartTimeSeconds());
        assertNull(supercut.getEndTimeSeconds());
        assertNull(supercut.getDurationSeconds());
        assertEquals(SupercutStatus.PENDING, supercut.getStatus());
        assertNull(supercut.getErrorMessage());
        assertNull(supercut.getInstagramPostId());
        assertNotNull(supercut.getCreatedAt());
        assertNull(supercut.getPublishedAt());
        assertNull(supercut.getPromotion());
    }

    @Test
    void testParameterizedConstructor() {
        Supercut supercut = new Supercut("Movie Trailer", "https://example.com/video.mp4", 10, 60);
        
        assertEquals("Movie Trailer", supercut.getTitle());
        assertEquals("https://example.com/video.mp4", supercut.getSourceVideoUrl());
        assertEquals(10, supercut.getStartTimeSeconds());
        assertEquals(60, supercut.getEndTimeSeconds());
        assertEquals(50, supercut.getDurationSeconds());
        assertEquals(SupercutStatus.PENDING, supercut.getStatus());
        assertNotNull(supercut.getCreatedAt());
    }

    @Test
    void testSettersAndGetters() {
        Supercut supercut = new Supercut();
        Promotion promotion = new Promotion("Test Promotion", "Description", "/img/promo.jpg");
        LocalDateTime createdAt = LocalDateTime.of(2024, 6, 15, 10, 30);
        LocalDateTime publishedAt = LocalDateTime.of(2024, 6, 16, 12, 0);
        
        supercut.setId(1L);
        supercut.setTitle("Action Clip");
        supercut.setSourceVideoUrl("https://example.com/source.mp4");
        supercut.setProcessedVideoUrl("/tmp/processed.mp4");
        supercut.setStartTimeSeconds(0);
        supercut.setEndTimeSeconds(30);
        supercut.setDurationSeconds(30);
        supercut.setStatus(SupercutStatus.READY);
        supercut.setErrorMessage(null);
        supercut.setInstagramPostId("ig-12345");
        supercut.setCreatedAt(createdAt);
        supercut.setPublishedAt(publishedAt);
        supercut.setPromotion(promotion);
        
        assertEquals(1L, supercut.getId());
        assertEquals("Action Clip", supercut.getTitle());
        assertEquals("https://example.com/source.mp4", supercut.getSourceVideoUrl());
        assertEquals("/tmp/processed.mp4", supercut.getProcessedVideoUrl());
        assertEquals(0, supercut.getStartTimeSeconds());
        assertEquals(30, supercut.getEndTimeSeconds());
        assertEquals(30, supercut.getDurationSeconds());
        assertEquals(SupercutStatus.READY, supercut.getStatus());
        assertNull(supercut.getErrorMessage());
        assertEquals("ig-12345", supercut.getInstagramPostId());
        assertEquals(createdAt, supercut.getCreatedAt());
        assertEquals(publishedAt, supercut.getPublishedAt());
        assertEquals(promotion, supercut.getPromotion());
    }

    @Test
    void testStatusTransitions() {
        Supercut supercut = new Supercut("Test", "https://example.com/video.mp4", 0, 30);
        
        assertEquals(SupercutStatus.PENDING, supercut.getStatus());
        
        supercut.setStatus(SupercutStatus.PROCESSING);
        assertEquals(SupercutStatus.PROCESSING, supercut.getStatus());
        
        supercut.setStatus(SupercutStatus.READY);
        assertEquals(SupercutStatus.READY, supercut.getStatus());
        
        supercut.setStatus(SupercutStatus.PUBLISHED);
        assertEquals(SupercutStatus.PUBLISHED, supercut.getStatus());
    }

    @Test
    void testFailedStatusWithErrorMessage() {
        Supercut supercut = new Supercut("Test", "https://example.com/video.mp4", 0, 30);
        
        supercut.setStatus(SupercutStatus.FAILED);
        supercut.setErrorMessage("Video processing failed. Please check the URL.");
        
        assertEquals(SupercutStatus.FAILED, supercut.getStatus());
        assertEquals("Video processing failed. Please check the URL.", supercut.getErrorMessage());
    }

    @Test
    void testCreatedAtIsSetOnCreation() {
        LocalDateTime before = LocalDateTime.now();
        Supercut supercut = new Supercut();
        LocalDateTime after = LocalDateTime.now();
        
        assertNotNull(supercut.getCreatedAt());
        assertTrue(!supercut.getCreatedAt().isBefore(before));
        assertTrue(!supercut.getCreatedAt().isAfter(after));
    }

    @Test
    void testDurationCalculation() {
        Supercut supercut = new Supercut("Test", "https://example.com/video.mp4", 10, 70);
        assertEquals(60, supercut.getDurationSeconds());
        
        supercut = new Supercut("Test2", "https://example.com/video2.mp4", 0, 90);
        assertEquals(90, supercut.getDurationSeconds());
        
        supercut = new Supercut("Test3", "https://example.com/video3.mp4", 5, 8);
        assertEquals(3, supercut.getDurationSeconds());
    }

    @Test
    void testPromotionAssociation() {
        Supercut supercut = new Supercut("Test", "https://example.com/video.mp4", 0, 30);
        assertNull(supercut.getPromotion());
        
        Promotion promotion = new Promotion("Movie Promo", "Description", "/img/promo.jpg");
        supercut.setPromotion(promotion);
        
        assertEquals(promotion, supercut.getPromotion());
        assertEquals("Movie Promo", supercut.getPromotion().getTitle());
    }
}
