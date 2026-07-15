package agent.demo.agent.tools.sql;

import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.Parenthesis;
import net.sf.jsqlparser.expression.operators.relational.*;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * SQL抽象语法树解析工具
 * 将SQL语句解析为AST，并支持遍历和表达式打印
 */
public class SqlAstTool implements Function<SqlAstTool.SqlRequest, SqlAstTool.SqlResponse> {

    public static final String DESCRIPTION = """
            SQL抽象语法树解析工具。将SQL语句解析为抽象语法树(AST)，并输出WHERE条件部分的JSON格式逻辑树。
            支持MySQL方言，可处理包含AND、OR等逻辑运算符的复杂查询条件。
            输入参数：sql - 要解析的SQL语句
            """;

    @Override
    public SqlResponse apply(SqlRequest request) {
        String sql = request.sql();
        if (sql == null || sql.trim().isEmpty()) {
            return new SqlResponse(false, "SQL语句不能为空", null, null, null);
        }

        try {
            // 解析SQL
            Statement statement = CCJSqlParserUtil.parse(sql);

            // 提取WHERE条件
            Expression whereCondition = extractWhereCondition(statement);

            if (whereCondition == null) {
                return new SqlResponse(true, "SQL解析成功，但没有WHERE条件", sql, null, null);
            }

            // 遍历并打印表达式（字符串格式，向后兼容）
            String astOutput = printExpression(whereCondition);

            // 转换为JSON格式的逻辑树
            Map<String, Object> expression = convertToJson(whereCondition);
            Map<String, Object> astJson = new HashMap<>();
            astJson.put("expression", expression);

            return new SqlResponse(true, "SQL解析成功", sql, astOutput, astJson);

        } catch (JSQLParserException e) {
            return new SqlResponse(false, "SQL语法错误: " + e.getMessage(), sql, null, null);
        } catch (Exception e) {
            return new SqlResponse(false, "解析异常: " + e.getMessage(), sql, null, null);
        }
    }

    /**
     * 从SQL语句中提取WHERE条件
     */
    private Expression extractWhereCondition(Statement statement) {
        if (statement instanceof Select select) {
            if (select.getSelectBody() instanceof PlainSelect plainSelect) {
                return plainSelect.getWhere();
            }
        }
        return null;
    }

    /**
     * 遍历并打印表达式（字符串格式）
     */
    private String printExpression(Expression expression) {
        if (expression == null) {
            return "";
        }

        String exprStr = expression.toString();
        exprStr = exprStr.replaceAll("(?i)\\s+AND\\s+", " AND ");
        exprStr = exprStr.replaceAll("(?i)\\s+OR\\s+", " OR ");

        return exprStr;
    }

    /**
     * 将表达式转换为JSON格式的逻辑树
     */
    private Map<String, Object> convertToJson(Expression expression) {
        if (expression == null) {
            return null;
        }

        Map<String, Object> node = new HashMap<>();

        // 处理括号表达式
        if (expression instanceof Parenthesis parenthesis) {
            return convertToJson(parenthesis.getExpression());
        }

        if (expression instanceof AndExpression and) {
            node.put("type", "And");
            node.put("left", convertToJson(and.getLeftExpression()));
            node.put("right", convertToJson(and.getRightExpression()));
        } else if (expression instanceof OrExpression or) {
            node.put("type", "Or");
            node.put("left", convertToJson(or.getLeftExpression()));
            node.put("right", convertToJson(or.getRightExpression()));
        } else if (expression instanceof GreaterThan gt) {
            node.put("type", "GT");
            node.put("left", convertToJson(gt.getLeftExpression()));
            node.put("right", convertToJson(gt.getRightExpression()));
        } else if (expression instanceof GreaterThanEquals gte) {
            node.put("type", "GTE");
            node.put("left", convertToJson(gte.getLeftExpression()));
            node.put("right", convertToJson(gte.getRightExpression()));
        } else if (expression instanceof MinorThan lt) {
            node.put("type", "LT");
            node.put("left", convertToJson(lt.getLeftExpression()));
            node.put("right", convertToJson(lt.getRightExpression()));
        } else if (expression instanceof MinorThanEquals lte) {
            node.put("type", "LTE");
            node.put("left", convertToJson(lte.getLeftExpression()));
            node.put("right", convertToJson(lte.getRightExpression()));
        } else if (expression instanceof EqualsTo eq) {
            node.put("type", "EQ");
            node.put("left", convertToJson(eq.getLeftExpression()));
            node.put("right", convertToJson(eq.getRightExpression()));
        } else if (expression instanceof NotEqualsTo neq) {
            node.put("type", "NEQ");
            node.put("left", convertToJson(neq.getLeftExpression()));
            node.put("right", convertToJson(neq.getRightExpression()));
        } else if (expression instanceof Column column) {
            node.put("type", "Column");
            node.put("value", column.getColumnName());
        } else if (expression instanceof net.sf.jsqlparser.expression.LongValue longValue) {
            node.put("type", "Literal");
            node.put("value", longValue.getValue());
        } else if (expression instanceof net.sf.jsqlparser.expression.DoubleValue doubleValue) {
            node.put("type", "Literal");
            node.put("value", doubleValue.getValue());
        } else if (expression instanceof net.sf.jsqlparser.expression.StringValue stringValue) {
            node.put("type", "Literal");
            node.put("value", stringValue.getValue());
        } else {
            // 未知类型，返回字符串表示
            node.put("type", "Unknown");
            node.put("value", expression.toString());
        }

        return node;
    }

    /**
     * SQL解析请求
     */
    public record SqlRequest(String sql) {}

    /**
     * SQL解析响应
     */
    public record SqlResponse(
        boolean success,
        String message,
        String originalSql,
        String whereAst,
        Map<String, Object> whereAstJson
    ) {}
}
