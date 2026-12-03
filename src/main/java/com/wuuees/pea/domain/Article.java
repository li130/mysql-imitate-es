package com.wuuees.pea.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文章表 articles。
 */
@Data
@TableName("articles")
public class Article {

    /** 主键，字符串 UUID，由应用层生成 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 标题 */
    @TableField("title")
    private String title;

    /** 正文 */
    @TableField("content")
    private String content;

    /** 发布时间，用于最近 N 天搜索窗口 */
    @TableField("created_at")
    private LocalDateTime createdAt;

    /** 最后更新时间 */
    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
