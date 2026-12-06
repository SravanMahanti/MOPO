package com.mopo.dto;

public class MovieListItemDto {
    private Long id;
    private Long movieId;
    private Integer position;
    private String note;
    // BU-10: the frontend renders title/poster/year per item, but the
    // backend only sent ids — items rendered as blank rows (or not at all).
    private String movieTitle;
    private String posterUrl;
    private Integer year;

    public MovieListItemDto() {
    }

    public MovieListItemDto(Long id, Long movieId, Integer position, String note) {
        this.id = id;
        this.movieId = movieId;
        this.position = position;
        this.note = note;
    }

    public MovieListItemDto(Long id, Long movieId, Integer position, String note,
                            String movieTitle, String posterUrl, Integer year) {
        this(id, movieId, position, note);
        this.movieTitle = movieTitle;
        this.posterUrl = posterUrl;
        this.year = year;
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

    public String getMovieTitle() {
        return movieTitle;
    }

    public void setMovieTitle(String movieTitle) {
        this.movieTitle = movieTitle;
    }

    public String getPosterUrl() {
        return posterUrl;
    }

    public void setPosterUrl(String posterUrl) {
        this.posterUrl = posterUrl;
    }

    public Integer getYear() {
        return year;
    }

    public void setYear(Integer year) {
        this.year = year;
    }
}
