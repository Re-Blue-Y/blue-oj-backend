package com.blue.blueojbackend.common;

import com.blue.blueojbackend.constant.CommonConstant;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 通用分页请求。
 */
@Data
public class PageRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 当前页
     */
    @Min(value = 1, message = "当前页必须大于等于 1")
    private long current = 1;

    /**
     * 每页展示的数量
     */
    @Min(value = 1, message = "每页数量必须大于等于 1")
    @Max(value = 100, message = "每页数量不能超过 100")
    private long pageSize = 10;

    /**
     * 选中的排序字段
     */
    @Size(max = 64, message = "排序字段长度不能超过 64")
    private String sortField;

    /**
     * 排序方式，分为降序排序(descend)和升序(ascend)排序
     */
    @Pattern(regexp = "ascend|descend", message = "排序方向只能是 ascend 或 descend")
    private String sortOrder = CommonConstant.SORT_ORDER_ASC;
}
