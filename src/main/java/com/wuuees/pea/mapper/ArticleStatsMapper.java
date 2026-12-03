package com.wuuees.pea.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wuuees.pea.domain.ArticleStats;
import com.wuuees.pea.dto.FieldAggregate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface ArticleStatsMapper extends BaseMapper<ArticleStats> {

    /**
     * 按字段聚合文档数和长度，用于重建 global_stats 缓存。
     *
     * @param cutoff 搜索窗口起点，null 表示全量
     */
    @Select("""
            <script>
            SELECT
                s.field AS field,
                COUNT(*) AS total_docs,
                COALESCE(SUM(s.doc_length), 0) AS sum_doc_len
            FROM article_stats s
            JOIN articles a ON a.id = s.article_id
            <where>
                <if test="cutoff != null">
                    a.created_at &gt;= #{cutoff}
                </if>
            </where>
            GROUP BY s.field
            </script>
            """)
    List<FieldAggregate> aggregateByField(@Param("cutoff") LocalDateTime cutoff);
}
