package com.mopo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.mopo.entity.Person;

@Repository
public interface PersonRepository extends JpaRepository<Person, Long> {
    java.util.Optional<Person> findFirstByNormalizedNameOrderByIdAsc(String normalizedName);
}
