package com.wuuees.pea.controller;

import com.wuuees.pea.dto.ArticleReq;
import com.wuuees.pea.dto.ArticleResp;
import com.wuuees.pea.dto.ArticleSearchResponse;
import com.wuuees.pea.service.ArticleSearchService;
import com.wuuees.pea.service.ArticleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文章 CRUD 与搜索接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/articles")
public class ArticleController {

    private final ArticleService articleService;

    private final ArticleSearchService articleSearchService;

    /**
     * 新增文章，同时建立倒排索引。
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ArticleResp create(@Valid @RequestBody ArticleReq request) {
        return ArticleResp.from(articleService.create(request));
    }

    /**
     * 查询文章详情。
     */
    @GetMapping("/{id}")
    public ArticleResp get(@PathVariable("id") String id) {
        return ArticleResp.from(articleService.getExisting(id));
    }

    /**
     * 修改文章，并全量重建该文章索引。
     */
    @PutMapping("/{id}")
    public ArticleResp update(@PathVariable("id") String id,
                             @Valid @RequestBody ArticleReq request) {
        return ArticleResp.from(articleService.update(id, request));
    }

    /**
     * 删除文章及其索引。
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") String id) {
        articleService.delete(id);
    }

    /**
     * 关键词搜索。
     *
     * @param query 查询词
     * @param mode  OR 或 AND
     * @param page  页码，从 0 开始
     * @param size  每页条数
     * @param fuzzy 是否启用模糊匹配
     * @param searchAfter search_after 游标，传入后使用游标分页
     */
    @GetMapping("/search")
    public ArticleSearchResponse search(
            @RequestParam("q") @Size(max = 200, message = "q 不能超过 200 个字符") String query,
            @RequestParam(value = "mode", defaultValue = "OR") String mode,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "fuzzy", defaultValue = "false") boolean fuzzy,
            @RequestParam(value = "searchAfter", required = false) String searchAfter) {
        return articleSearchService.search(query, mode, page, size, fuzzy, searchAfter);
    }
}
