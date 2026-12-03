package com.wuuees.pea.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wuuees.pea.domain.ArticleInvertedIndex;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface ArticleInvertedIndexMapper extends BaseMapper<ArticleInvertedIndex> {

    /**
     * 查询当前搜索窗口内的词项词典，用于模糊匹配候选扩展。
     */
    @Select("""
            <script>
            SELECT DISTINCT i.term
            FROM article_inverted_index i
            JOIN articles a ON a.id = i.article_id
            <where>
                <if test="cutoff != null">
                    AND a.created_at &gt;= #{cutoff}
                </if>
                AND CHAR_LENGTH(i.term) &gt;= #{minLength}
            </where>
            ORDER BY i.term
            LIMIT #{limit}
            </script>
            """)
    List<String> selectDictionaryTerms(@Param("cutoff") LocalDateTime cutoff,
                                       @Param("minLength") int minLength,
                                       @Param("limit") int limit);
}
