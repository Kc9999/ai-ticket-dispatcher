package com.zxf.ticketdispatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class PagedResponse<T> {

        @Schema(description = "数据列表")
    private List<T> content;
        @Schema(description = "当前页码（0-based）")
    private int page;
        @Schema(description = "每页条数")
    private int size;
        @Schema(description = "总记录数")
    private long totalElements;
        @Schema(description = "总页数")
    private int totalPages;

    public PagedResponse(List<T> content, int page, int size, long totalElements) {
        this.content = content;
        this.page = page;
        this.size = size;
        this.totalElements = totalElements;
        this.totalPages = (int) Math.ceil((double) totalElements / size);
    }
}
