package com.mopo.repository;

import com.mopo.entity.Theatre;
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
class TheatreRepositoryTest {

    @Autowired
    private TheatreRepository theatreRepository;

    @Autowired
    private TicketSalesRepository ticketSalesRepository;

    @BeforeEach
    void setUp() {
        ticketSalesRepository.deleteAll();
        theatreRepository.deleteAll();
    }

    @Test
    void testSaveTheatre() {
        Theatre theatre = new Theatre("PVR Cinemas", "Mumbai", 5, 500);
        Theatre savedTheatre = theatreRepository.save(theatre);
        
        assertNotNull(savedTheatre.getId());
        assertEquals("PVR Cinemas", savedTheatre.getName());
        assertEquals("Mumbai", savedTheatre.getCity());
    }

    @Test
    void testFindById() {
        Theatre theatre = new Theatre("INOX", "Delhi", 8, 800);
        Theatre savedTheatre = theatreRepository.save(theatre);

        Optional<Theatre> found = theatreRepository.findById(savedTheatre.getId());
        
        assertTrue(found.isPresent());
        assertEquals("INOX", found.get().getName());
    }

    @Test
    void testFindByIdNotFound() {
        Optional<Theatre> found = theatreRepository.findById(999L);
        assertFalse(found.isPresent());
    }

    @Test
    void testFindByCity() {
        theatreRepository.save(new Theatre("PVR Mumbai", "Mumbai", 5, 500));
        theatreRepository.save(new Theatre("INOX Mumbai", "Mumbai", 6, 600));
        theatreRepository.save(new Theatre("PVR Delhi", "Delhi", 4, 400));

        List<Theatre> mumbaiTheatres = theatreRepository.findByCity("Mumbai");
        List<Theatre> delhiTheatres = theatreRepository.findByCity("Delhi");

        assertEquals(2, mumbaiTheatres.size());
        assertEquals(1, delhiTheatres.size());
    }

    @Test
    void testFindByState() {
        Theatre theatre1 = new Theatre("PVR Bandra", "Mumbai", 5, 500);
        theatre1.setState("Maharashtra");
        theatreRepository.save(theatre1);

        Theatre theatre2 = new Theatre("INOX Thane", "Thane", 4, 400);
        theatre2.setState("Maharashtra");
        theatreRepository.save(theatre2);

        Theatre theatre3 = new Theatre("PVR Connaught", "Delhi", 6, 600);
        theatre3.setState("Delhi");
        theatreRepository.save(theatre3);

        List<Theatre> maharashtraTheatres = theatreRepository.findByState("Maharashtra");
        List<Theatre> delhiTheatres = theatreRepository.findByState("Delhi");

        assertEquals(2, maharashtraTheatres.size());
        assertEquals(1, delhiTheatres.size());
    }

    @Test
    void testFindByIsActiveTrue() {
        Theatre active1 = new Theatre("Active Theatre 1", "Mumbai", 5, 500);
        active1.setIsActive(true);
        theatreRepository.save(active1);

        Theatre active2 = new Theatre("Active Theatre 2", "Delhi", 4, 400);
        active2.setIsActive(true);
        theatreRepository.save(active2);

        Theatre inactive = new Theatre("Inactive Theatre", "Chennai", 3, 300);
        inactive.setIsActive(false);
        theatreRepository.save(inactive);

        List<Theatre> activeTheatres = theatreRepository.findByIsActiveTrue();

        assertEquals(2, activeTheatres.size());
    }

    @Test
    void testFindByNameContainingIgnoreCase() {
        theatreRepository.save(new Theatre("PVR Cinemas Bandra", "Mumbai", 5, 500));
        theatreRepository.save(new Theatre("PVR INOX Thane", "Thane", 4, 400));
        theatreRepository.save(new Theatre("Cinepolis", "Delhi", 6, 600));

        List<Theatre> pvrTheatres = theatreRepository.findByNameContainingIgnoreCase("pvr");

        assertEquals(2, pvrTheatres.size());
    }

    @Test
    void testDeleteTheatre() {
        Theatre theatre = new Theatre("Test Theatre", "Mumbai", 3, 300);
        Theatre savedTheatre = theatreRepository.save(theatre);
        Long theatreId = savedTheatre.getId();

        theatreRepository.deleteById(theatreId);

        assertFalse(theatreRepository.findById(theatreId).isPresent());
    }

    @Test
    void testUpdateTheatre() {
        Theatre theatre = new Theatre("Original Name", "Mumbai", 3, 300);
        Theatre savedTheatre = theatreRepository.save(theatre);

        savedTheatre.setName("Updated Name");
        savedTheatre.setTotalScreens(5);
        savedTheatre.setTotalSeats(500);
        Theatre updatedTheatre = theatreRepository.save(savedTheatre);

        assertEquals("Updated Name", updatedTheatre.getName());
        assertEquals(5, updatedTheatre.getTotalScreens());
        assertEquals(500, updatedTheatre.getTotalSeats());
        assertEquals(savedTheatre.getId(), updatedTheatre.getId());
    }

    @Test
    void testFindAll() {
        theatreRepository.save(new Theatre("Theatre 1", "Mumbai", 5, 500));
        theatreRepository.save(new Theatre("Theatre 2", "Delhi", 4, 400));
        theatreRepository.save(new Theatre("Theatre 3", "Chennai", 3, 300));

        List<Theatre> allTheatres = theatreRepository.findAll();
        assertEquals(3, allTheatres.size());
    }

    @Test
    void testCount() {
        assertEquals(0, theatreRepository.count());

        theatreRepository.save(new Theatre("Theatre 1", "Mumbai", 5, 500));
        theatreRepository.save(new Theatre("Theatre 2", "Delhi", 4, 400));

        assertEquals(2, theatreRepository.count());
    }

    @Test
    void testSaveTheatreWithAllFields() {
        Theatre theatre = new Theatre("Complete Theatre", "Mumbai", 10, 1000);
        theatre.setLocation("Bandra West");
        theatre.setState("Maharashtra");
        theatre.setCountry("India");
        theatre.setPincode("400050");
        theatre.setContactEmail("contact@theatre.com");
        theatre.setContactPhone("+91-22-12345678");
        theatre.setOwnerName("John Doe");
        theatre.setIsActive(true);

        Theatre savedTheatre = theatreRepository.save(theatre);

        assertNotNull(savedTheatre.getId());
        assertEquals("Bandra West", savedTheatre.getLocation());
        assertEquals("Maharashtra", savedTheatre.getState());
        assertEquals("India", savedTheatre.getCountry());
        assertEquals("400050", savedTheatre.getPincode());
        assertEquals("contact@theatre.com", savedTheatre.getContactEmail());
        assertEquals("+91-22-12345678", savedTheatre.getContactPhone());
        assertEquals("John Doe", savedTheatre.getOwnerName());
        assertTrue(savedTheatre.getIsActive());
    }
}
