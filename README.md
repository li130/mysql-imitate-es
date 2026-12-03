<div align="center">

# mysql-imitate-es

**用 MySQL 实现轻量级全文检索：IK 分词 + 自定义倒排索引 + BM25 排序**

[![Java](https://img.shields.io/badge/Java-17-orange?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.0.2-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?style=for-the-badge&logo=mysql&logoColor=white)](https://www.mysql.com/)
[![H2](https://img.shields.io/badge/H2-Development-blue?style=for-the-badge)](https://www.h2database.com/)
[![Tests](https://img.shields.io/badge/Tests-10%20passed-brightgreen?style=for-the-badge)](./src/test/java)

</div>

> 一个面向中小规模业务的 MySQL 全文检索参考实现。不是 Elasticsearch 的完整替代品，而是把关键词检索、相关度排序和索引一致性落到熟悉的 MySQL 中。

![Luma Search Dashboard](docs/images/dashboard.png)

## 为什么做这个项目

很多业务一开始只需要“标题/正文关键词搜索 + 相关度排序”，为此引入 Elasticsearch 集群会显著增加运维成本。这个项目探索一条更轻量的路线：

- 用 MySQL 保存文章和倒排索引。
- 用 IK Analyzer 完成中文分词。
- 用 `article_stats` 保存文档长度。
- 用 `global_stats` 缓存 BM25 需要的全局统计。
- 用一条 SQL 完成候选召回、BM25 打分、排序和分页。
- 用可配置的最近 N 天窗口控制数据规模，默认只搜索最近 30 天。

适合文章、公告、知识库、工单等中小规模搜索场景，不适合直接承载千万级文档或高并发低延迟搜索。

---

## 功能特性

| 能力 | 说明 |
|---|---|
| 文章 CRUD | 新增、查询、修改、删除 |
| IK 中文分词 | 写入和查询共用同一套分词规则 |
| 自定义倒排索引 | `term + article_id + field` 唯一 |
| BM25 排序 | 使用 `N`、`df`、`tf`、`dl`、`avgdl` |
| 字段加权 | 默认标题权重 `3.0`，正文权重 `1.0` |
| OR / AND | 任一命中或全部命中，扩展词按原始查询词分组 |
| 分页 | 支持页码分页和 `searchAfter` 游标分页，单页最大 100 条 |
| 模糊搜索 | 基于当前窗口词典的受限 Levenshtein 编辑距离扩展 |
| 同义词 | 配置化词组扩展，默认示例包含 JVM / Java / 虚拟机 |
| 词位置 | `positions` 保存字段内 token 位置，为短语查询预留 |
| 时间窗口 | 默认最近 30 天，设为 0 使用全量 |
| 统计缓存 | dirty + TTL + 定时重建，不逐篇累加 |
| 索引一致性 | 文章、倒排记录、文档统计同一事务 |
| Web 工作台 | 搜索、编辑、删除、详情、统计刷新 |
| 双数据库 | 开发使用 H2，生产可切换 MySQL 8 |

---

## 页面预览

### 搜索结果

![Search Results](docs/images/search-results.png)

### 响应式布局

![Responsive Layout](docs/images/mobile.png)

前端是零构建的原生 ES Modules + CSS，由 Spring Boot 直接从 `src/main/resources/static` 提供，不需要 Node.js 或 npm。

---

## 快速开始

### 环境要求

- JDK 17+
- Maven 3.8+
- 默认使用文件模式 H2，无需额外安装数据库

### 启动

```bash
mvn spring-boot:run
```

访问：

- Web 搜索工作台：<http://localhost:8080/>
- H2 控制台：<http://localhost:8080/h2-console>
- 搜索接口：<http://localhost:8080/api/articles/search?q=MySQL>

H2 连接信息：

```text
JDBC URL: jdbc:h2:file:./data/mysql-imitate-es;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;AUTO_SERVER=TRUE
User: sa
Password: 空
```

首次启动会自动执行 `src/main/resources/db/h2/schema.sql`。

### 运行测试

```bash
mvn test
```

当前包含 10 个测试，覆盖分词、OR/AND、索引更新、删除清理、30 天窗口和前端静态资源。

---

## 整体架构

```text
Browser / API Client
        │
        ▼
ArticleController ───────────────┐
        │                        │
        ▼                        ▼
ArticleService             ArticleSearchService
  │   │   │                   │   │   │
  │   │   │                   │   │   └─ ArticleSearchMapper（BM25 SQL）
  │   │   │                   │   └───── GlobalStatsService.ensureFresh()
  │   │   │                   └───────── AnalyzerService
  │   │   └─ delete / update / create
  │   │
  │   └─ ArticleIndexService
  │        ├─ AnalyzerService
  │        ├─ ArticleInvertedIndexService
  │        └─ ArticleStatsService
  │
  └─ GlobalStatsService.markDirty()
```

### 核心设计

1. **文章是源数据**：`articles` 保存标题、正文和时间。
2. **倒排表负责召回**：`article_inverted_index` 保存词项到文章的映射。
3. **文档统计负责归一化**：`article_stats` 保存每个字段的 token 长度。
4. **全局统计负责 BM25 参数**：`global_stats` 只保存标题和正文两行聚合缓存。
5. **索引写入跟随文章事务**：避免文章成功但索引失败。

---

## 数据库设计

### `articles`

文章主表。

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | `VARCHAR(36)` | 文章 UUID |
| `title` | `VARCHAR(255)` | 标题 |
| `content` | `MEDIUMTEXT` | 正文 |
| `created_at` | `DATETIME` | 搜索窗口使用 |
| `updated_at` | `DATETIME` | 更新时间 |

### `article_inverted_index`

倒排索引表。

| 字段 | 说明 |
|---|---|
| `term` | 归一化后的词项 |
| `article_id` | 文章 ID |
| `field` | `1=标题`，`2=正文` |
| `term_freq` | 该词在字段中出现的次数 |
| `positions` | JSON 数组，例如 `[0,3,7]`，记录该词在字段 token 序列中的位置 |

唯一键：

```sql
UNIQUE KEY uk_term_article_field (term, article_id, field)
```

### `article_stats`

每篇文章、每个字段的长度统计。

```sql
PRIMARY KEY (article_id, field)
```

`doc_length` 是分词后保留重复项的 token 总数，不是去重词数。

### `global_stats`

BM25 全局统计缓存，固定只有两行。

| 字段 | 说明 |
|---|---|
| `field` | `1=标题`，`2=正文` |
| `total_docs` | 窗口内文档数 `N` |
| `sum_doc_len` | 窗口内文档长度总和 |
| `avg_doc_len` | 平均文档长度 `avgdl` |

> `global_stats` 不是业务数据，而是可以从 `article_stats` 完整重建的缓存。

### 历史数据回填 `positions`

新增和修改文章会自动写入 `positions`。升级前已有的倒排记录不会自动变化，需要执行一次全量重建：

```http
POST /api/admin/search/reindex?batchSize=200
```

接口按文章主键分批扫描，逐篇在独立事务中重建倒排索引和 `article_stats`，完成后标记 `global_stats` 失效。修改分词器、停用词或分析规则后，也应使用该接口重建历史索引。

> 全量重建会真实写入数据库，生产环境建议在低峰期执行，并确认管理接口已加鉴权。

---

## 30 天搜索窗口

默认配置：

```yaml
app:
  search:
    recent-days: 30
```

窗口同时作用于三处：

1. 搜索候选文章：`articles.created_at >= cutoff`。
2. 文档频率 `df`：只统计窗口内的倒排记录。
3. 全局统计 `N` 和 `avgdl`：只聚合窗口内的 `article_stats`。

这样可以保证 BM25 的所有参数来自同一个数据集。

```text
最近 30 天：recent-days: 30
全量搜索：  recent-days: 0
```

修改配置后需要重启应用。切换窗口后，统计缓存会按新窗口重新聚合。

---

## 索引写入链路

### 新增文章

```text
参数校验
  → 生成 UUID
  → 写入 articles
  → 标题分词
  → 正文分词
  → 按词频生成倒排记录
  → 批量写入 article_inverted_index
  → 写入 article_stats
  → 标记 global_stats dirty
  → 提交事务
```

### 修改文章

```text
查询旧文章
  → 更新 articles
  → 删除旧倒排记录
  → 删除旧 article_stats
  → 重新分词并写入新索引
  → 标记 global_stats dirty
  → 提交事务
```

### 删除文章

```text
删除 articles
  → 删除 article_inverted_index
  → 删除 article_stats
  → 标记 global_stats dirty
  → 提交事务
```

---

## 分词规则

`AnalyzerService` 负责写入和查询共用的文本分析：

1. 使用 IK Analyzer 分词。
2. 去除首尾空白。
3. 英文统一小写。
4. 过滤空词。
5. 过滤超过 `max-term-length` 的词。
6. 过滤内置停用词和配置的扩展停用词。
7. 可选过滤中文单字。
8. 保留重复 token，用于词频和文档长度。

配置示例：

```yaml
app:
  analyzer:
    max-term-length: 64
    drop-single-cjk-char: true
    extra-stopwords:
      - 我们
      - 你们
      - 他们
```

> 修改分词规则后，必须重建历史文章的倒排索引，否则新旧数据会使用不同的分析结果。

---

## BM25 排序

对每个字段分别计算：

```text
N     = global_stats.total_docs
df    = 包含该词的文档数
tf    = term_freq
dl    = article_stats.doc_length
avgdl = global_stats.avg_doc_len
```

IDF：

```text
idf = ln(1 + (N - df + 0.5) / (df + 0.5))
```

TF 归一化：

```text
tfPart = tf * (k1 + 1)
          / (tf + k1 * (1 - b + b * dl / avgdl))
```

字段得分：

```text
fieldScore = idf * tfPart
```

最终得分：

```text
score = titleWeight * titleScore
      + contentWeight * contentScore
```

默认参数：

```yaml
app:
  search:
    k1: 1.2
    b: 0.75
    title-weight: 3.0
    content-weight: 1.0
```

搜索 SQL 使用派生表完成：

- `df` 派生表：计算查询词在窗口内的文档频率。
- `scored` 派生表：按字段计算 BM25 并汇总。
- 最终查询：关联文章、排序、分页。

使用派生表而不是 CTE，是为了兼容 H2 2.1 在预编译语句中的 CTE 参数绑定问题；MySQL 8 同样支持这种写法。

<details>
<summary>为什么标题权重更重要？</summary>

标题通常更精炼，包含文章主题的概率更高。默认给标题 `3.0` 权重，可以让标题命中关键词的文章排在正文命中关键词的文章之前。权重可以通过 `app.search.title-weight` 调整。

</details>

---

## `searchAfter` 游标分页

页码分页需要执行 `OFFSET`，页数越深，数据库跳过和丢弃的行越多。`searchAfter` 使用上一页最后一条记录作为游标，避免数据库通过 `OFFSET` 跳过前排结果。

排序键固定为：

```text
score DESC, updated_at DESC, id DESC
```

游标包含 `score`、`updatedAt`、`id` 三个字段，以 URL-safe Base64 JSON 返回。客户端不需要理解内容，只需在下次请求中原样传回 `searchAfter`。

```http
GET /api/articles/search?q=Spring&size=20
GET /api/articles/search?q=Spring&size=20&searchAfter=eyJzY29yZSI6...
```

当响应中的 `nextSearchAfter` 为 `null` 时，表示没有更多结果。`total` 始终是满足查询条件的总命中数，不会因为游标位置而减少。

> 游标用于保持一致的分页遍历，不是安全令牌。排序键或查询条件发生变化时，应重新从第一页开始。

---

## 模糊搜索与同义词

### 同义词

同义词通过配置分组：

```yaml
app:
  search:
    synonym-groups:
      - "jvm,java,虚拟机"
      - "全文检索,搜索"
      - "mysql,数据库"
```

每个配置词都会先经过同一个 `AnalyzerService`，因此查询“虚拟机”可以匹配包含 `jvm` 或 `java` 的文章。同义词默认启用，不需要请求参数。

### 模糊搜索

模糊搜索默认关闭，通过请求参数开启：

```http
GET /api/articles/search?q=sprng&fuzzy=true
```

服务会从当前搜索窗口的倒排词典中筛选候选词，并要求：

- 编辑距离不超过 `fuzzy-max-edits`，当前支持 1 或 2。
- 前 `fuzzy-prefix-length` 个字符相同。
- 原始词长度不小于 `fuzzy-min-term-length`。
- 每个原始词最多扩展 `fuzzy-max-candidates` 个候选词。
- 一次查询最多保留 `max-expanded-terms` 个扩展词。

模糊扩展会限制词典扫描行数，避免查询时全表扫描词项。

### AND 模式如何保持语义

每个原始查询词会形成一个扩展组。例如查询 `spring boot` 时：

```text
组 1: spring, java, jvm
组 2: boot
```

AND 模式要求文章至少命中每个组中的一个词，而不是简单要求所有扩展词同时出现，避免同义词和模糊候选扩大查询后语义失真。

---

## 全局统计缓存

`global_stats` 不逐篇累加，而是从 `article_stats` 聚合重建。

### 为什么不增量维护

增量维护容易出现统计漂移：

- 更新文章后忘记扣减旧长度。
- 删除文章后忘记扣减。
- 事务回滚导致加减不平衡。
- 并发写入造成覆盖更新。
- 时间窗口变化后历史统计无法自然退化。

因此本项目采用：

```text
article_stats 是源数据
global_stats 是可重建缓存
```

### 刷新策略

`GlobalStatsService` 使用三层策略：

1. **dirty 标记**：文章写入后标记失效，下次搜索前重建。
2. **TTL**：默认 5 分钟，超时后下次搜索重建。
3. **定时任务**：默认每天凌晨 3 点重建。

```yaml
app:
  search:
    stats-cache-minutes: 5
    stats-refresh-cron: "0 0 3 * * ?"
```

### 管理接口

```http
GET  /api/admin/search/stats
POST /api/admin/search/stats/rebuild
```

Web 工作台的“索引概览”也提供了查看和手动重建入口。

> 生产环境必须给管理接口加鉴权，或者只暴露在内部网络。

---

## Web 搜索工作台

前端位于：

```text
src/main/resources/static
├── index.html
├── styles.css
├── app.js
├── api.js
├── articles.js
├── search.js
├── stats.js
├── utils.js
└── assets
    └── search-hero.png
```

### 已实现交互

- 中英文关键词搜索。
- OR / AND 模式切换。
- BM25 分数和命中词高亮。
- `searchAfter` 游标分页与“加载更多”。
- 可切换的模糊匹配和同义词扩展。
- 文章详情查看。
- 文章新建、编辑、删除。
- 索引指标展示。
- 统计缓存手动重建。
- 最近搜索本地历史。
- `/` 或 `Ctrl/Cmd + K` 聚焦搜索框。
- 移动端折叠菜单和响应式布局。

### 设计系统

颜色、圆角、阴影、动画都集中在 `styles.css` 的 CSS 变量中：

```css
:root {
  --primary: 156 64% 29%;
  --primary-strong: 158 72% 19%;
  --primary-soft: 151 58% 93%;
  --accent: 83 76% 69%;
  --ink: 160 22% 12%;
  --muted: 156 8% 42%;
  --canvas: 150 20% 97%;
  --surface: 0 0% 100%;
  --line: 150 15% 89%;
}
```

前端没有构建步骤，所有请求直接访问同源 `/api`，因此不存在跨域问题。

---

## API

### 新增文章

```http
POST /api/articles
Content-Type: application/json
```

```json
{
  "title": "Spring Boot 入门",
  "content": "Spring 是 Java 框架，Boot 可以快速创建 Java 应用"
}
```

### 查询详情

```http
GET /api/articles/{id}
```

### 修改文章

```http
PUT /api/articles/{id}
Content-Type: application/json
```

### 删除文章

```http
DELETE /api/articles/{id}
```

### 搜索

```http
GET /api/articles/search?q=Spring%20Boot&mode=OR&page=0&size=20&fuzzy=false
GET /api/articles/search?q=Spring%20Boot&mode=OR&size=20&searchAfter=eyJzY29yZSI6...
```

| 参数 | 默认值 | 说明 |
|---|---|---|
| `q` | 必填 | 查询词，最大 200 字符 |
| `mode` | `OR` | `OR` 或 `AND` |
| `page` | `0` | 页码，从 0 开始；使用 `searchAfter` 时忽略 |
| `size` | `20` | 每页条数，最大 100 |
| `fuzzy` | `false` | 是否启用模糊候选词扩展 |
| `searchAfter` | 空 | 上一页返回的游标；传入后使用游标分页 |

响应示例：

```json
{
  "total": 1,
  "page": 0,
  "size": 20,
  "tookMs": 12,
  "nextSearchAfter": null,
  "items": [
    {
      "id": "c2de6548067d43fe9650fd4309bb363c",
      "title": "Spring Boot 入门",
      "snippet": "Spring 是 Java 框架，Boot 可以快速创建 Java 应用",
      "createdAt": "2026-12-03T14:39:42",
      "updatedAt": "2026-12-03T14:39:42",
      "score": 3.821
    }
  ]
}
```

搜索列表只返回正文摘要，不返回完整 `content`。

---

## 项目结构

```text
mysql-imitate-es
├── docs
│   └── images
│       ├── dashboard.png
│       ├── search-results.png
│       └── mobile.png
├── sql
│   └── init.text
├── src/main
│   ├── java/com/wuuees/pea
│   │   ├── config
│   │   ├── constant
│   │   ├── controller
│   │   ├── domain
│   │   ├── dto
│   │   ├── exception
│   │   ├── mapper
│   │   └── service
│   └── resources
│       ├── db/h2/schema.sql
│       ├── static
│       ├── application.yaml
│       └── application-mysql.yaml
└── src/test/java/com/wuuees/pea
    ├── controller
    │   └── ArticleApiIntegrationTest.java
    └── service
        ├── AnalyzerServiceTest.java
        └── RecentWindowIntegrationTest.java
```

---

## 切换 MySQL 8

### 1. 创建数据库

```sql
CREATE DATABASE mysql_imitate_es
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;
```

### 2. 执行建表脚本

```bash
mysql -uroot -p mysql_imitate_es < sql/init.text
```

### 3. 配置环境变量

```bash
export MYSQL_URL="jdbc:mysql://localhost:3306/mysql_imitate_es?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
export MYSQL_USERNAME=root
export MYSQL_PASSWORD=your_password
```

### 4. 使用 MySQL Profile 启动

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=mysql
```

### MySQL 注意事项

- 生产库的 `term` 列使用 `utf8mb4_bin`，避免排序规则造成词项歧义。
- 应用层仍然统一小写，数据库排序规则作为第二道保险。
- 不建议在应用启动时自动执行生产 DDL。
- 当前 MySQL DDL 和 Profile 尚未在真实 MySQL 8 实例上完成运行验证。

---

## 配置说明

```yaml
app:
  analyzer:
    max-term-length: 64
    drop-single-cjk-char: true
    extra-stopwords:
      - 我们
      - 你们
      - 他们

  search:
    k1: 1.2
    b: 0.75
    title-weight: 3.0
    content-weight: 1.0
    recent-days: 30
    stats-cache-minutes: 5
    stats-refresh-cron: "0 0 3 * * ?"
    max-page-size: 100
    max-query-terms: 16
    max-expanded-terms: 64
    snippet-length: 240
    fuzzy-enabled: true
    fuzzy-max-edits: 2
    fuzzy-min-term-length: 3
    fuzzy-prefix-length: 1
    fuzzy-max-candidates: 20
    fuzzy-dictionary-limit: 50000
    synonym-groups:
      - "jvm,java,虚拟机"
      - "全文检索,搜索"
      - "mysql,数据库"
```

| 配置 | 说明 |
|---|---|
| `recent-days` | 搜索窗口，0 表示全量 |
| `k1` | BM25 词频饱和参数 |
| `b` | BM25 文档长度归一化参数 |
| `title-weight` | 标题字段权重 |
| `content-weight` | 正文字段权重 |
| `stats-cache-minutes` | 统计缓存 TTL |
| `max-query-terms` | 原始查询词最大数量 |
| `max-expanded-terms` | 同义词和模糊扩展后的总词数上限 |
| `snippet-length` | 正文摘要长度 |
| `fuzzy-enabled` | 是否允许请求启用模糊搜索 |
| `fuzzy-max-edits` | 最大编辑距离，当前限制为 1 或 2 |
| `fuzzy-min-term-length` | 小于该长度的词不做模糊扩展 |
| `fuzzy-prefix-length` | 候选词必须相同的前缀长度 |
| `fuzzy-max-candidates` | 每个原始查询词的最大模糊候选数 |
| `fuzzy-dictionary-limit` | 模糊词典最大扫描行数 |
| `synonym-groups` | 逗号分隔的同义词词组 |

---

## 性能与一致性

### 写放大

一篇文章的倒排记录数约等于：

```text
标题不同词数 + 正文不同词数
```

长文章会产生大量 postings，需要控制正文长度、单篇 token 数和批量插入大小。

### 查询放大

BM25 查询会扫描查询词对应的 postings。高频词会造成较大扫描量，可以通过以下方式优化：

- 限制查询词数量。
- 使用 `EXPLAIN` 检查索引。
- 高频词加入停用词或单独降权。
- 深分页改为 `search_after`。
- 搜索列表不返回完整正文。

### 一致性

- 文章、倒排索引、文档统计在同一本地事务中。
- `global_stats` 是缓存，允许短暂不新鲜。
- 当前没有消息队列和异步索引，优先保证一致性。
- 多实例部署时，每个实例有独立 dirty/TTL 状态，但共享 `global_stats`；生产环境建议使用单实例重建或分布式锁。

---

## 测试覆盖

```bash
mvn test
```

当前测试覆盖：

- 英文小写归一化和词频统计。
- 停用词与中文单字过滤。
- 中文单字保留开关。
- 新增文章后可以搜索。
- OR / AND 行为。
- 修改文章后旧词失效、新词生效。
- 删除文章后索引清理。
- 非法 mode 返回 400。
- `positions` 写入重复 token 的位置，并可通过重建接口回填。
- `searchAfter` 遍历全部分页且无重复。
- 模糊搜索按需启用，同义词默认扩展。
- 非法 `searchAfter` 返回 400。
- 30 天窗口外的文章不参与搜索和统计。
- Web 工作台首页和前端 JS 资源可正常访问。

当前共 14 个测试。

---

## 已知边界

这个项目适合作为中小规模搜索的起点，但不包含：

- 短语查询和跨度查询（`positions` 已就绪，但尚未实现查询语义）。
- 拼音、拼写纠错和自定义评分插件。
- 多维聚合和 Facet。
- 异步索引和 Outbox。
- 分布式索引、分片和副本。
- 管理接口鉴权。
- 全量重建进度查询、断点续跑和失败重试。

如果业务接近这些能力边界，建议迁移到 Elasticsearch、OpenSearch 或云搜索服务。

---

## 常见问题

### 为什么默认搜索不到旧文章？

默认 `recent-days: 30`。把配置改成 `0` 后重启即可全量搜索。

### 为什么 `global_stats` 只有两行？

因为当前只有标题和正文两个字段，每个字段一行，不是每篇文章一行。

### 为什么修改文章后旧词还能搜到？

检查 `ArticleIndexService.rebuildIndex` 是否先删除旧倒排记录，并确认文章更新和索引重建处于同一事务。

### 为什么中文单字搜不到？

默认 `drop-single-cjk-char: true`。改成 `false` 后需要重建历史索引。

### 为什么启动时提示 `ArticleStats` 没有主键？

这是 MyBatis-Plus 对联合主键实体的限制。当前通过 Wrapper 完成插入和删除，不使用 `getById` / `removeById`，不影响运行。

### 前端需要单独启动吗？

不需要。前端由 Spring Boot 静态资源处理器提供，访问 `http://localhost:8080/` 即可。

---

## 后续路线

- [ ] 搜索结果高亮命中词列表。
- [x] `search_after` 深分页。
- [x] 同义词词典。
- [x] 全量索引重建任务。
- [ ] 管理接口鉴权。
- [ ] 使用 `positions` 实现短语查询。
- [ ] 拼音搜索。
- [ ] 标签、分类过滤。
- [ ] 多实例分布式统计重建锁。
- [ ] MySQL 8 真实环境兼容性验证。

---

## 总结

这个项目的核心不是“用 MySQL 做一个假的 Elasticsearch”，而是建立一条完整、可理解、可维护的搜索链路：

```text
文章写入
  → IK 分词
  → 倒排索引
  → 文档长度统计
  → 查询召回
  → BM25 打分
  → 字段加权
  → 排序分页
```

在业务规模可控、搜索模式以关键词为主的场景下，它提供了一种减少中间件依赖的可行方案。
