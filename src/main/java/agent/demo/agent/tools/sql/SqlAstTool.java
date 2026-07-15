package agent.demo.agent.tools.sql;

import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;

import java.util.function.Function;

/**
 * SQL抽象语法树解析工具
 * 将SQL语句解析为AST，并支持遍历和表达式打印
 */
public class SqlAstTool implements Function<SqlAstTool.SqlRequest, SqlAstTool.SqlResponse> {

    public static final String DESCRIPTION = """
            SQL抽象语法树解析工具。将SQL语句解析为抽象语法树(AST)，并输出WHERE条件部分的表达式结构。
            支持MySQL方言，可处理包含AND、OR等逻辑运算符的复杂查询条件。
            输入参数：sql - 要解析的SQL语句
            """;

    @Override
    public SqlResponse apply(SqlRequest request) {
        String sql = request.sql();
        if (sql == null || sql.trim().isEmpty()) {
            return new SqlResponse(false, "SQL语句不能为空", null, null);
        }

        try {
            // 解析SQL
            Statement statement = CCJSqlParserUtil.parse(sql);

            // 提取WHERE条件
            Expression whereCondition = extractWhereCondition(statement);

            if (whereCondition == null) {
                return new SqlResponse(true, "SQL解析成功，但没有WHERE条件", sql, null);
            }

            // 遍历并打印表达式
            String astOutput = printExpression(whereCondition);

            return new SqlResponse(true, "SQL解析成功", sql, astOutput);

        } catch (JSQLParserException e) {
            return new SqlResponse(false, "SQL语法错误: " + e.getMessage(), sql, null);
        } catch (Exception e) {
            return new SqlResponse(false, "解析异常: " + e.getMessage(), sql, null);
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
     * 遍历并打印表达式
     */
    private String printExpression(Expression expression) {
        if (expression == null) {
            return "";
        }

        // 使用JSqlParser的toString()方法获取表达式的字符串表示
        // 这会自动处理所有类型的表达式
        String exprStr = expression.toString();

        // 格式化输出，使AND/OR更清晰
        exprStr = exprStr.replaceAll("(?i)\\s+AND\\s+", " AND ");
        exprStr = exprStr.replaceAll("(?i)\\s+OR\\s+", " OR ");

        return exprStr;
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
        String whereAst
    ) {}
}
