package edu.course.cms.store;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import java.time.LocalDateTime;

public class Article {
    @com.baomidou.mybatisplus.annotation.TableId(type = com.baomidou.mybatisplus.annotation.IdType.AUTO)
    public Long id;
    public Long categoryId;
    public String title;
    public String body;
    public String status;
    @TableField(fill = FieldFill.INSERT)
    public LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    public LocalDateTime updatedAt;
    @TableLogic
    public Integer deleted;
}

