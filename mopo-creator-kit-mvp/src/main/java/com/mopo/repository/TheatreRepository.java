package com.mopo.repository;

import com.mopo.entity.Theatre;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TheatreRepository extends JpaRepository<Theatre, Long> {
    
    List<Theatre> findByCity(String city);
    
    List<Theatre> findByState(String state);
    
    List<Theatre> findByIsActiveTrue();
    
    List<Theatre> findByNameContainingIgnoreCase(String name);
}
