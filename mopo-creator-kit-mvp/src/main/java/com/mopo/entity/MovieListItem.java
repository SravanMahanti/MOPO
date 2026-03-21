package com.mopo.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "movie_list_item")
public class MovieListItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long listId;

    @Column(nullable = false)
    private Long movieId;

    @Column(nullable = false)
    private Integer position;

    @Column(length = 500)
    private String note;

    public MovieListItem() {
    }

    public MovieListItem(Long listId, Long movieId, Integer position, String note) {
        this.listId = listId;
        this.movieId = movieId;
        this.position = position;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getListId() {
        return listId;
    }

    public void setListId(Long listId) {
        this.listId = listId;
    }

    public Long getMovieId() {
        return movieId;
    }

    public void setMovieId(Long movieId) {
        this.movieId = movieId;
    }

    public Integer getPosition() {
        return position;
    }

    public void setPosition(Integer position) {
        this.position = position;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
