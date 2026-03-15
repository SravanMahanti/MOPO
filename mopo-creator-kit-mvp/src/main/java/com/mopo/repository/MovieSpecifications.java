package com.mopo.repository;

import com.mopo.entity.Movie;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class MovieSpecifications {

    private MovieSpecifications() {}

    public static Specification<Movie> withFilters(String query, String genre, String language) {
        return (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("cast")), pattern),
                        cb.like(cb.lower(root.get("director")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }

            if (genre != null && !genre.isBlank()) {
                predicates.add(
                        cb.like(cb.lower(root.get("genre")), "%" + genre.toLowerCase() + "%")
                );
            }

            if (language != null && !language.isBlank()) {
                predicates.add(
                        cb.like(cb.lower(root.get("language")), "%" + language.toLowerCase() + "%")
                );
            }

            return predicates.isEmpty()
                    ? cb.conjunction()
                    : cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
