package com.tencent.supersonic.common.jsqlparser;

import com.google.common.collect.Sets;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.SelectItem;

import java.util.Set;

public class FieldAcquireVisitor extends ExpressionVisitorAdapter {

    private Set<String> fields;
    private Set<String> aliases = Sets.newHashSet();

    public FieldAcquireVisitor(Set<String> fields) {
        this.fields = fields;
    }

    @Override
    public void visit(Column column) {
        String columnName = column.getColumnName();
        fields.add(columnName);
    }

    @Override
    public void visit(SelectItem selectItem) {
        Alias alias = selectItem.getAlias();
        if (alias != null) {
            aliases.add(alias.getName());
        }

        Expression expression = selectItem.getExpression();
        if (expression != null) {
            expression.accept(this);
        }
    }


    public static void main(String[] args) {
        // 测试用例1: 简单SELECT语句
        String sql1 = "SELECT id, name, age FROM users";
        testSqlParsing(sql1, "简单字段查询");

        // 测试用例2: 包含聚合函数的SELECT语句
        String sql2 = "SELECT SUM(amount), COUNT(user_id), AVG(price) FROM orders";
        testSqlParsing(sql2, "聚合函数查询");

        // 测试用例3: 聚合函数带别名
        String sql3 = "SELECT MAX(salary) as max_salary, MIN(age) as min_age FROM employees";
        testSqlParsing(sql3, "带别名的聚合函数");

        // 测试用例4: 复杂表达式
        String sql4 = "SELECT SUM(price * quantity), COUNT(DISTINCT customer_id) FROM order_items";
        testSqlParsing(sql4, "复杂表达式和去重计数");
    }

    private static void testSqlParsing(String sql, String description) {
        System.out.println("=== " + description + " ===");
        System.out.println("SQL: " + sql);

        try {
            // 使用JSQLParser解析SQL
            net.sf.jsqlparser.statement.Statement statement =
                    net.sf.jsqlparser.parser.CCJSqlParserUtil.parse(sql);

            if (statement instanceof net.sf.jsqlparser.statement.select.Select) {
                net.sf.jsqlparser.statement.select.Select selectStatement =
                        (net.sf.jsqlparser.statement.select.Select) statement;

                // 获取PlainSelect
                net.sf.jsqlparser.statement.select.PlainSelect plainSelect =
                        (net.sf.jsqlparser.statement.select.PlainSelect) selectStatement;

                // 创建FieldAcquireVisitor测试
                java.util.Set<String> fields = new java.util.HashSet<>();
                FieldAcquireVisitor visitor = new FieldAcquireVisitor(fields);

                // 遍历SELECT项
                for (net.sf.jsqlparser.statement.select.SelectItem<?> selectItem :
                        plainSelect.getSelectItems()) {
                    selectItem.accept(visitor);
                }

                System.out.println("提取的字段: " + fields);
                System.out.println();
            }
        } catch (Exception e) {
            System.err.println("解析SQL时出错: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
