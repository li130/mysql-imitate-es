package com.wuuees.pea.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 新增或修改文章的请求体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleReq {

    @NotBlank(message = "title 不能为空")
    @Size(max = 255, message = "title 不能超过 255 个字符")
    private String title;

    @NotBlank(message = "content 不能为空")
    @Size(max = 1_000_000, message = "content 不能超过 1000000 个字符")
    private String content;
}
