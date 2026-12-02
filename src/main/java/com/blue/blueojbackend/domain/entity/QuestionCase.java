package com.blue.blueojbackend.domain.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.ToString;

import java.io.Serializable;
import java.time.LocalDateTime;

@TableName("question_case")
@Data
public class QuestionCase implements Serializable {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long questionId;
    private Integer caseVersion;
    private Integer caseOrder;

    @ToString.Exclude
    private String inputData;

    @ToString.Exclude
    private String expectedOutput;

    private Integer isSample;

    @TableField(value = "createTime", fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
