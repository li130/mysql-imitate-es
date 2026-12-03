package com.wuuees.pea.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wuuees.pea.config.SearchProperties;
import com.wuuees.pea.constant.ArticleField;
import com.wuuees.pea.domain.GlobalStats;
import com.wuuees.pea.dto.FieldAggregate;
import com.wuuees.pea.mapper.ArticleStatsMapper;
import com.wuuees.pea.mapper.GlobalStatsMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 全局统计缓存服务。
 *
 * 设计要点：
 * 1. global_stats 只保存标题、正文两行，不随文章逐篇累加；
 * 2. 每次从 article_stats 重新聚合，避免长期运行后的统计漂移；
 * 3. 搜索前按 TTL 或 dirty 标记按需刷新；
 * 4. 同时提供每日定时重建和手动重建入口。
 */
@Slf4j
@Service
public class GlobalStatsService {

    private final GlobalStatsMapper globalStatsMapper;

    private final ArticleStatsMapper articleStatsMapper;

    private final SearchProperties searchProperties;

    private final TransactionTemplate transactionTemplate;

    /** 上次成功重建时间，进程重启后会重新构建 */
    private final AtomicLong lastBuiltAt = new AtomicLong(0L);

    /** 文章新增、修改、删除后标记缓存失效 */
    private final AtomicBoolean dirty = new AtomicBoolean(true);

    public GlobalStatsService(GlobalStatsMapper globalStatsMapper,
                              ArticleStatsMapper articleStatsMapper,
                              SearchProperties searchProperties,
                              PlatformTransactionManager transactionManager) {
        this.globalStatsMapper = globalStatsMapper;
        this.articleStatsMapper = articleStatsMapper;
        this.searchProperties = searchProperties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * 应用启动后预热缓存。失败只记录日志，不阻塞应用启动。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        try {
            rebuild();
        } catch (Exception ex) {
            log.warn("预热 global_stats 失败，将在首次搜索时重试", ex);
        }
    }

    /**
     * 每日定时重建，避免缓存长期未刷新。
     */
    @Scheduled(cron = "${app.search.stats-refresh-cron:0 0 3 * * ?}")
    public void scheduledRebuild() {
        try {
            rebuild();
            log.info("global_stats 定时重建完成");
        } catch (Exception ex) {
            log.error("global_stats 定时重建失败", ex);
        }
    }

    /**
     * 文章写入、修改、删除后调用，下一次搜索会重新聚合。
     */
    public void markDirty() {
        dirty.set(true);
    }

    /**
     * 搜索前调用。缓存未过期时直接返回，否则同步重建。
     */
    public void ensureFresh() {
        long ttlMillis = Math.max(searchProperties.getStatsCacheMinutes(), 0) * 60_000L;
        boolean expired = System.currentTimeMillis() - lastBuiltAt.get() > ttlMillis;
        if (dirty.get() || lastBuiltAt.get() == 0L || expired) {
            rebuild();
        }
    }

    /**
     * 从 article_stats 重新聚合 global_stats。
     * synchronized 防止同一实例内多个请求同时重建。
     */
    public synchronized void rebuild() {
        LocalDateTime cutoff = cutoff();
        transactionTemplate.executeWithoutResult(status -> {
            List<FieldAggregate> aggregates = articleStatsMapper.aggregateByField(cutoff);
            Map<Byte, FieldAggregate> aggregateMap = new HashMap<>();
            for (FieldAggregate aggregate : aggregates) {
                aggregateMap.put(aggregate.getField(), aggregate);
            }

            upsert(ArticleField.TITLE, aggregateMap.get(ArticleField.TITLE));
            upsert(ArticleField.CONTENT, aggregateMap.get(ArticleField.CONTENT));
        });

        lastBuiltAt.set(System.currentTimeMillis());
        dirty.set(false);
        log.debug("global_stats 重建完成，cutoff={}", cutoff);
    }

    /**
     * 查询当前统计缓存，管理接口使用。
     */
    public List<GlobalStats> listStats() {
        ensureFresh();
        return globalStatsMapper.selectList(
                new LambdaQueryWrapper<GlobalStats>().orderByAsc(GlobalStats::getField)
        );
    }

    private void upsert(byte field, FieldAggregate aggregate) {
        long totalDocs = aggregate == null || aggregate.getTotalDocs() == null
                ? 0L : aggregate.getTotalDocs();
        long sumDocLen = aggregate == null || aggregate.getSumDocLen() == null
                ? 0L : aggregate.getSumDocLen();
        double avgDocLen = totalDocs == 0L ? 0D : (double) sumDocLen / totalDocs;

        GlobalStats stats = globalStatsMapper.selectById(field);
        if (stats == null) {
            stats = new GlobalStats();
            stats.setField(field);
            stats.setTotalDocs(totalDocs);
            stats.setSumDocLen(sumDocLen);
            stats.setAvgDocLen(avgDocLen);
            globalStatsMapper.insert(stats);
        } else {
            stats.setTotalDocs(totalDocs);
            stats.setSumDocLen(sumDocLen);
            stats.setAvgDocLen(avgDocLen);
            globalStatsMapper.updateById(stats);
        }
    }

    private LocalDateTime cutoff() {
        int recentDays = searchProperties.getRecentDays();
        return recentDays > 0 ? LocalDateTime.now().minusDays(recentDays) : null;
    }
}
