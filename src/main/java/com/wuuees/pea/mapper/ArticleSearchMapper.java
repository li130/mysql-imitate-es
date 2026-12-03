package com.wuuees.pea.mapper;

import com.wuuees.pea.dto.ArticleSearchHit;
import com.wuuees.pea.dto.ArticleSearchQuery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * BM25 搜索 Mapper。
 */
@Mapper
public interface ArticleSearchMapper {

    /**
     * 返回按 BM25 分数倒序的文章摘要。
     */
    @Results(id = "articleSearchHitResult", value = {
            @Result(column = "id", property = "id"),
            @Result(column = "title", property = "title"),
            @Result(column = "snippet", property = "snippet"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt"),
            @Result(column = "score", property = "score")
    })
    @Select("""
            <script>
            SELECT
                a.id,
                a.title,
                SUBSTRING(a.content, 1, #{q.snippetLength}) AS snippet,
                a.created_at,
                a.updated_at,
                sc.score
            FROM (
                SELECT
                    i.article_id,
                    SUM(
                        (CASE WHEN i.field = 1 THEN #{q.titleWeight} ELSE #{q.contentWeight} END)
                        * LN(1 + (g.total_docs - d.df + 0.5) / (d.df + 0.5))
                        * (i.term_freq * (#{q.k1} + 1))
                        / (
                            i.term_freq
                            + #{q.k1} * (
                                1 - #{q.b}
                                + #{q.b} * s.doc_length / NULLIF(g.avg_doc_len, 0)
                            )
                        )
                    ) AS score
                FROM article_inverted_index i
                JOIN (
                    SELECT
                        i2.term,
                        i2.field,
                        COUNT(DISTINCT i2.article_id) AS df
                    FROM article_inverted_index i2
                    JOIN articles a2 ON a2.id = i2.article_id
                    WHERE i2.term IN
                    <foreach collection="q.terms" item="term" open="(" separator="," close=")">
                        #{term}
                    </foreach>
                    <if test="q.cutoff != null">
                        AND a2.created_at &gt;= #{q.cutoff}
                    </if>
                    GROUP BY i2.term, i2.field
                ) d
                    ON d.term = i.term
                   AND d.field = i.field
                JOIN article_stats s
                    ON s.article_id = i.article_id
                   AND s.field = i.field
                JOIN global_stats g
                    ON g.field = i.field
                JOIN articles a ON a.id = i.article_id
                WHERE i.term IN
                <foreach collection="q.terms" item="term" open="(" separator="," close=")">
                    #{term}
                </foreach>
                <if test="q.cutoff != null">
                    AND a.created_at &gt;= #{q.cutoff}
                </if>
                GROUP BY i.article_id
                <if test="q.andMode">
                    HAVING COUNT(DISTINCT CASE
                        <foreach collection="q.termGroups" item="group" index="groupIndex">
                            WHEN i.term IN
                            <foreach collection="group" item="term" open="(" separator="," close=")">
                                #{term}
                            </foreach>
                            THEN #{groupIndex}
                        </foreach>
                    END) = #{q.termGroupCount}
                </if>
            ) sc
            JOIN articles a ON a.id = sc.article_id
            <where>
                <if test="q.searchAfterMode">
                    AND (
                        sc.score &lt; #{q.afterScore}
                        OR (
                            sc.score = #{q.afterScore}
                            AND (
                                a.updated_at &lt; #{q.afterUpdatedAt}
                                OR (
                                    a.updated_at = #{q.afterUpdatedAt}
                                    AND a.id &lt; #{q.afterId}
                                )
                            )
                        )
                    )
                </if>
            </where>
            ORDER BY sc.score DESC, a.updated_at DESC, a.id DESC
            <choose>
                <when test="q.searchAfterMode">
                    LIMIT #{q.limit}
                </when>
                <otherwise>
                    LIMIT #{q.limit} OFFSET #{q.offset}
                </otherwise>
            </choose>
            </script>
            """)
    List<ArticleSearchHit> search(@Param("q") ArticleSearchQuery query);

    /**
     * 统计命中的文章总数，不参与 BM25 计算。
     */
    @Select("""
            <script>
            SELECT COUNT(*)
            FROM (
                SELECT i.article_id
                FROM article_inverted_index i
                JOIN articles a ON a.id = i.article_id
                WHERE i.term IN
                <foreach collection="q.terms" item="term" open="(" separator="," close=")">
                    #{term}
                </foreach>
                <if test="q.cutoff != null">
                    AND a.created_at &gt;= #{q.cutoff}
                </if>
                GROUP BY i.article_id
                <if test="q.andMode">
                    HAVING COUNT(DISTINCT CASE
                        <foreach collection="q.termGroups" item="group" index="groupIndex">
                            WHEN i.term IN
                            <foreach collection="group" item="term" open="(" separator="," close=")">
                                #{term}
                            </foreach>
                            THEN #{groupIndex}
                        </foreach>
                    END) = #{q.termGroupCount}
                </if>
            ) matched
            </script>
            """)
    long count(@Param("q") ArticleSearchQuery query);
}
