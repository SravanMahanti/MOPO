package com.mopo.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TheatreTest {

    @Test
    void testDefaultConstructor() {
        Theatre theatre = new Theatre();
        assertNull(theatre.getId());
        assertNull(theatre.getName());
        assertNull(theatre.getCity());
        assertNull(theatre.getTotalScreens());
        assertNull(theatre.getTotalSeats());
        assertTrue(theatre.getIsActive()); // Default value is true
    }

    @Test
    void testParameterizedConstructor() {
        Theatre theatre = new Theatre("PVR Cinemas", "Mumbai", 5, 500);
        
        assertEquals("PVR Cinemas", theatre.getName());
        assertEquals("Mumbai", theatre.getCity());
        assertEquals(5, theatre.getTotalScreens());
        assertEquals(500, theatre.getTotalSeats());
        assertTrue(theatre.getIsActive());
    }

    @Test
    void testSettersAndGetters() {
        Theatre theatre = new Theatre();
        
        theatre.setId(1L);
        theatre.setName("INOX");
        theatre.setLocation("Bandra West");
        theatre.setCity("Mumbai");
        theatre.setState("Maharashtra");
        theatre.setCountry("India");
        theatre.setPincode("400050");
        theatre.setTotalScreens(8);
        theatre.setTotalSeats(800);
        theatre.setContactEmail("contact@inox.com");
        theatre.setContactPhone("+91-22-12345678");
        theatre.setOwnerName("John Doe");
        theatre.setIsActive(true);
        
        assertEquals(1L, theatre.getId());
        assertEquals("INOX", theatre.getName());
        assertEquals("Bandra West", theatre.getLocation());
        assertEquals("Mumbai", theatre.getCity());
        assertEquals("Maharashtra", theatre.getState());
        assertEquals("India", theatre.getCountry());
        assertEquals("400050", theatre.getPincode());
        assertEquals(8, theatre.getTotalScreens());
        assertEquals(800, theatre.getTotalSeats());
        assertEquals("contact@inox.com", theatre.getContactEmail());
        assertEquals("+91-22-12345678", theatre.getContactPhone());
        assertEquals("John Doe", theatre.getOwnerName());
        assertTrue(theatre.getIsActive());
    }

    @Test
    void testSetIsActiveFalse() {
        Theatre theatre = new Theatre("Test Theatre", "Delhi", 3, 300);
        theatre.setIsActive(false);
        
        assertFalse(theatre.getIsActive());
    }

    @Test
    void testTheatreWithNullOptionalFields() {
        Theatre theatre = new Theatre("Minimal Theatre", "Chennai", 2, 200);
        
        assertNull(theatre.getId());
        assertNull(theatre.getLocation());
        assertNull(theatre.getState());
        assertNull(theatre.getCountry());
        assertNull(theatre.getPincode());
        assertNull(theatre.getContactEmail());
        assertNull(theatre.getContactPhone());
        assertNull(theatre.getOwnerName());
    }

    @Test
    void testUpdateTheatreFields() {
        Theatre theatre = new Theatre("Original Name", "Original City", 1, 100);
        
        theatre.setName("Updated Name");
        theatre.setCity("Updated City");
        theatre.setTotalScreens(10);
        theatre.setTotalSeats(1000);
        
        assertEquals("Updated Name", theatre.getName());
        assertEquals("Updated City", theatre.getCity());
        assertEquals(10, theatre.getTotalScreens());
        assertEquals(1000, theatre.getTotalSeats());
    }
}
