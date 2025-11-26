package com.mopo.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PromotionTest {

    @Test
    void testDefaultConstructor() {
        Promotion promotion = new Promotion();
        assertNull(promotion.getId());
        assertNull(promotion.getTitle());
        assertNull(promotion.getDescription());
        assertNull(promotion.getImageUrl());
    }

    @Test
    void testParameterizedConstructor() {
        Promotion promotion = new Promotion("Action Movie", "Exciting action movie promotion", "/img/action.jpg");
        assertEquals("Action Movie", promotion.getTitle());
        assertEquals("Exciting action movie promotion", promotion.getDescription());
        assertEquals("/img/action.jpg", promotion.getImageUrl());
    }

    @Test
    void testSettersAndGetters() {
        Promotion promotion = new Promotion();
        
        promotion.setId(1L);
        promotion.setTitle("Test Promotion");
        promotion.setDescription("Test Description");
        promotion.setImageUrl("/img/test.jpg");

        assertEquals(1L, promotion.getId());
        assertEquals("Test Promotion", promotion.getTitle());
        assertEquals("Test Description", promotion.getDescription());
        assertEquals("/img/test.jpg", promotion.getImageUrl());
    }

    @Test
    void testPromotionWithEmptyImageUrl() {
        Promotion promotion = new Promotion("Movie Title", "Description", "");
        assertEquals("", promotion.getImageUrl());
    }

    @Test
    void testPromotionWithNullImageUrl() {
        Promotion promotion = new Promotion("Movie Title", "Description", null);
        assertNull(promotion.getImageUrl());
    }

    @Test
    void testUpdatePromotionFields() {
        Promotion promotion = new Promotion("Original Title", "Original Description", "/img/original.jpg");
        
        promotion.setTitle("Updated Title");
        promotion.setDescription("Updated Description");
        promotion.setImageUrl("/img/updated.jpg");

        assertEquals("Updated Title", promotion.getTitle());
        assertEquals("Updated Description", promotion.getDescription());
        assertEquals("/img/updated.jpg", promotion.getImageUrl());
    }
}
