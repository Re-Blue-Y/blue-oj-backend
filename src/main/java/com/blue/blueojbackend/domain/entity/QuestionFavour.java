package com.blue.blueojbackend.domain.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@TableName("question_favour")
@Data
public class QuestionFavour implements Serializable {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long questionId;
    private Long userId;

    @TableField(value = "createTime", fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
