package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.data.domain.Page;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class PagedResponse<T> {
    private List<T> items;
    private int page;
    private int size;
    private long totalItems;
    private int totalPages;
    private boolean hasNext;
    private boolean hasPrevious;

    public static <T> PagedResponse<T> from(Page<T> springPage) {
        PagedResponse<T> response = new PagedResponse<>();
        response.items = springPage.getContent();
        response.page = springPage.getNumber();
        response.size = springPage.getSize();
        response.totalItems = springPage.getTotalElements();
        response.totalPages = springPage.getTotalPages();
        response.hasNext = springPage.hasNext();
        response.hasPrevious = springPage.hasPrevious();
        return response;
    }

    public static <T> PagedResponse<T> of(List<T> items, int page, int size, long totalItems) {
        PagedResponse<T> response = new PagedResponse<>();
        response.items = items;
        response.page = page;
        response.size = size;
        response.totalItems = totalItems;
        response.totalPages = (int) Math.ceil((double) totalItems / size);
        response.hasNext = page < response.totalPages - 1;
        response.hasPrevious = page > 0;
        return response;
    }

    public List<T> getItems() { return items; }
    public void setItems(List<T> items) { this.items = items; }
    public int getPage() { return page; }
    public void setPage(int page) { this.page = page; }
    public int getSize() { return size; }
    public void setSize(int size) { this.size = size; }
    public long getTotalItems() { return totalItems; }
    public void setTotalItems(long totalItems) { this.totalItems = totalItems; }
    public int getTotalPages() { return totalPages; }
    public void setTotalPages(int totalPages) { this.totalPages = totalPages; }
    public boolean isHasNext() { return hasNext; }
    public void setHasNext(boolean hasNext) { this.hasNext = hasNext; }
    public boolean isHasPrevious() { return hasPrevious; }
    public void setHasPrevious(boolean hasPrevious) { this.hasPrevious = hasPrevious; }
}
