package agent.demo.agent.tools.sql;

import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.select.Select;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * SQL执行工具
 * 在SQLite数据库上执行只读查询SQL，返回脱敏后的结果集（最多50行）。
 * 通过JSqlParser校验只允许单条SELECT语句，敏感字段(phone/id_card/email)输出掩码。
 */
public class SqlExecutorTool implements Function<SqlExecutorTool.Request, SqlExecutorTool.Response> {

    public static final String DESCRIPTION = """
            SQL执行工具。在SQLite数据库上执行SELECT查询并返回结果。
            仅允许单条SELECT语句，INSERT/UPDATE/DELETE/DROP等会被拒绝。
            结果最多返回50行，phone/id_card/email等敏感字段自动脱敏。
            输入参数：sql - 要执行的SELECT语句；dbPath - SQLite数据库路径（可选，默认 data/nl2sql_demo.db）
            """;

    public static final String DEFAULT_DB_PATH = "data/nl2sql_demo.db";

    /** 单条响应最多返回的行数 */
    public static final int MAX_ROWS = 50;

    @Override
    public Response apply(Request request) {
        String sql = request.sql();
        if (sql == null || sql.trim().isEmpty()) {
            return new Response(false, "SQL语句不能为空", 0, null, null, false);
        }
        String dbPath = request.dbPath() == null || request.dbPath().trim().isEmpty()
                ? DEFAULT_DB_PATH : request.dbPath();

        // 用JSqlParser校验：只允许单条SELECT语句
        Statement statement;
        try {
            Statements statements = CCJSqlParserUtil.parseStatements(sql);
            List<Statement> statementList = statements.getStatements();
            if (statementList.size() != 1) {
                return new Response(false, "只允许执行单条SQL语句", 0, null, null, false);
            }
            statement = statementList.get(0);
        } catch (Exception e) {
            return new Response(false, "SQL解析失败: " + e.getMessage(), 0, null, null, false);
        }
        if (!(statement instanceof Select)) {
            return new Response(false, "只允许执行SELECT查询语句", 0, null, null, false);
        }

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
             java.sql.Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();
            List<String> columns = new ArrayList<>(columnCount);
            for (int i = 1; i <= columnCount; i++) {
                columns.add(meta.getColumnLabel(i));
            }

            List<Map<String, Object>> rows = new ArrayList<>();
            int rowCount = 0;
            while (rs.next()) {
                rowCount++;
                if (rows.size() >= MAX_ROWS) {
                    continue; // 继续计数，但不再收集行
                }
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= columnCount; i++) {
                    String column = meta.getColumnLabel(i);
                    row.put(column, mask(column, rs.getObject(i)));
                }
                rows.add(row);
            }

            boolean truncated = rowCount > MAX_ROWS;
            String message = "查询成功，共 " + rowCount + " 行" + (truncated ? "，仅返回前 " + MAX_ROWS + " 行" : "");
            return new Response(true, message, rowCount, columns, rows, truncated);

        } catch (Exception e) {
            return new Response(false, "SQL执行失败: " + e.getMessage(), 0, null, null, false);
        }
    }

    /**
     * 敏感字段脱敏：phone 前3****后4；id_card 前6********后4；email 首字符***@域名
     */
    private static Object mask(String column, Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString();
        switch (column.toLowerCase()) {
            case "phone":
                return text.length() >= 7
                        ? text.substring(0, 3) + "****" + text.substring(text.length() - 4)
                        : "****";
            case "id_card":
                return text.length() >= 10
                        ? text.substring(0, 6) + "********" + text.substring(text.length() - 4)
                        : "********";
            case "email":
                int at = text.indexOf('@');
                return at > 0 ? text.charAt(0) + "***@" + text.substring(at + 1) : "***";
            default:
                return value;
        }
    }

    /**
     * 请求记录类
     * dbPath 为SQLite数据库路径，可空（默认 data/nl2sql_demo.db）
     */
    public record Request(String sql, String dbPath) {
        public Request(String sql) {
            this(sql, null);
        }
    }

    /**
     * 响应记录类
     */
    public record Response(
        boolean success,
        String message,
        int rowCount,
        List<String> columns,
        List<Map<String, Object>> rows,
        boolean truncated
    ) {}
}
