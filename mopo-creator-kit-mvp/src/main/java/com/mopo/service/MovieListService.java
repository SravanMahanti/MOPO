package com.mopo.service;

import com.mopo.entity.MovieList;
import com.mopo.entity.MovieListItem;
import com.mopo.entity.MovieListLike;
import com.mopo.repository.MovieListItemRepository;
import com.mopo.repository.MovieListLikeRepository;
import com.mopo.repository.MovieListRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class MovieListService {

    private static final Logger log = LoggerFactory.getLogger(MovieListService.class);

    @Autowired
    private MovieListRepository movieListRepository;

    @Autowired
    private MovieListItemRepository movieListItemRepository;

    @Autowired
    private MovieListLikeRepository movieListLikeRepository;

    /**
     * Create a new movie list.
     */
    public MovieList createList(Long userId, String title, String description, Boolean isPublic) {
        // BR-18: validate before hitting the DB — a blank title used to
        // trip the NOT NULL constraint and the raw SQL text was returned
        // to the client.
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title is required");
        }
        MovieList list = new MovieList(userId, title, description, isPublic);
        return movieListRepository.save(list);
    }

    /**
     * Get a list by ID with its items.
     */
    public MovieList getListWithItems(Long listId) {
        return movieListRepository.findById(listId)
                .orElseThrow(() -> new IllegalArgumentException("List not found: " + listId));
    }

    /** Items of a list, in position order (empty list when the list has none). */
    public List<MovieListItem> getListItems(Long listId) {
        return movieListItemRepository.findByListIdOrderByPosition(listId);
    }

    /**
     * Update a list (only by owner).
     */
    public MovieList updateList(Long listId, Long userId, String title, String description, Boolean isPublic) {
        MovieList list = movieListRepository.findByIdAndUserId(listId, userId)
                .orElseThrow(() -> new IllegalArgumentException("List not found or not owned by user"));

        // BR-18: same blank-title guard as createList — a null/blank title
        // must not reach the DB constraint.
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title is required");
        }
        list.setTitle(title);
        list.setDescription(description);
        list.setIsPublic(isPublic);
        list.setUpdatedAt(LocalDateTime.now());

        return movieListRepository.save(list);
    }

    /**
     * Delete a list (only by owner).
     */
    @Transactional
    public void deleteList(Long listId, Long userId) {
        MovieList list = movieListRepository.findByIdAndUserId(listId, userId)
                .orElseThrow(() -> new IllegalArgumentException("List not found or not owned by user"));

        // Delete all items in the list
        movieListItemRepository.deleteAll(movieListItemRepository.findByListId(listId));

        // Delete all likes on the list
        List<MovieListLike> likes = movieListLikeRepository.findAll();
        likes.stream()
                .filter(like -> like.getListId().equals(listId))
                .forEach(movieListLikeRepository::delete);

        movieListRepository.delete(list);
    }

    /**
     * Add a movie to a list.
     */
    public MovieListItem addMovieToList(Long listId, Long userId, Long movieId, String note) {
        MovieList list = movieListRepository.findByIdAndUserId(listId, userId)
                .orElseThrow(() -> new IllegalArgumentException("List not found or not owned by user"));

        // Check if movie already in list
        if (movieListItemRepository.findByListIdAndMovieId(listId, movieId).isPresent()) {
            throw new IllegalArgumentException("Movie already in list");
        }

        long itemCount = movieListItemRepository.countByListId(listId);
        Integer position = (int) (itemCount + 1);

        MovieListItem item = new MovieListItem(listId, movieId, position, note);
        return movieListItemRepository.save(item);
    }

    /**
     * Remove a movie from a list.
     */
    public void removeMovieFromList(Long listId, Long userId, Long movieId) {
        MovieList list = movieListRepository.findByIdAndUserId(listId, userId)
                .orElseThrow(() -> new IllegalArgumentException("List not found or not owned by user"));

        MovieListItem item = movieListItemRepository.findByListIdAndMovieId(listId, movieId)
                .orElseThrow(() -> new IllegalArgumentException("Movie not in list"));

        movieListItemRepository.delete(item);
    }

    /**
     * Reorder items in a list.
     */
    public void reorderItems(Long listId, Long userId, List<Long> movieIdOrder) {
        MovieList list = movieListRepository.findByIdAndUserId(listId, userId)
                .orElseThrow(() -> new IllegalArgumentException("List not found or not owned by user"));

        for (int i = 0; i < movieIdOrder.size(); i++) {
            MovieListItem item = movieListItemRepository.findByListIdAndMovieId(listId, movieIdOrder.get(i))
                    .orElseThrow(() -> new IllegalArgumentException("Movie not in list"));

            item.setPosition(i + 1);
            movieListItemRepository.save(item);
        }
    }

    /**
     * Like a list (toggle).
     */
    @Transactional
    public boolean toggleLike(Long listId, Long userId) {
        MovieList list = movieListRepository.findById(listId)
                .orElseThrow(() -> new IllegalArgumentException("List not found: " + listId));

        if (movieListLikeRepository.existsByListIdAndUserId(listId, userId)) {
            // Unlike
            Optional<MovieListLike> like = movieListLikeRepository.findByListIdAndUserId(listId, userId);
            if (like.isPresent()) {
                movieListLikeRepository.delete(like.get());
            }
            list.setLikeCount(Math.max(0, list.getLikeCount() - 1));
            movieListRepository.save(list);
            return false;
        } else {
            // Like
            MovieListLike like = new MovieListLike(listId, userId);
            movieListLikeRepository.save(like);
            list.setLikeCount(list.getLikeCount() + 1);
            movieListRepository.save(list);
            return true;
        }
    }

    /**
     * Check if a user likes a list.
     */
    public boolean isLikedByUser(Long listId, Long userId) {
        return movieListLikeRepository.existsByListIdAndUserId(listId, userId);
    }

    /**
     * Get trending public lists (top liked).
     */
    public List<MovieList> getTrendingLists(int limit) {
        return movieListRepository.findTrendingLists(limit);
    }

    /**
     * Get user's lists.
     */
    public List<MovieList> getUserLists(Long userId) {
        return movieListRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /**
     * Search for public lists by title.
     */
    public List<MovieList> searchLists(String searchTerm) {
        if (searchTerm == null || searchTerm.trim().isEmpty()) {
            return movieListRepository.findPublicOrderByLikeCountDesc();
        }
        return movieListRepository.searchByTitleContaining(searchTerm);
    }
}
