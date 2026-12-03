package com.wuuees.pea.constant;

/**
 * 倒排索引字段编号，必须与数据库 field 列和搜索 SQL 保持一致。
 */
public final class ArticleField {

    public static final byte TITLE = 1;

    public static final byte CONTENT = 2;

    private ArticleField() {
    }
}
