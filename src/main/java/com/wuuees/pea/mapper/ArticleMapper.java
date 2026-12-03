package com.wuuees.pea.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import com.wuuees.pea.domain.Article;

@Mapper
public interface ArticleMapper extends BaseMapper<Article> {
}
