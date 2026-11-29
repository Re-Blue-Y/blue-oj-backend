package com.blue.blueojbackend.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResultVO<T> {
    private long currentPage;
    private long pageSize;
    private long totalData;
    private List<T> data;
}
