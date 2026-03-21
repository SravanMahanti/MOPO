package com.mopo.dto;

public class MovieListItemDto {
    private Long id;
    private Long movieId;
    private Integer position;
    private String note;

    public MovieListItemDto() {
    }

    public MovieListItemDto(Long id, Long movieId, Integer position, String note) {
        this.id = id;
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
