package agent.demo.agent.tools.sql;

import agent.demo.agent.tools.nl.NlToSqlTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SqlExecutorTool单元测试
 */
class SqlExecutorToolTest {

    @TempDir
    Path tempDir;

    private SqlExecutorTool sqlExecutorTool;
    private String dbPath;

    @BeforeEach
    void setUp() throws Exception {
        sqlExecutorTool = new SqlExecutorTool();
        dbPath = tempDir.resolve("test.db").toString();

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE customer(id INTEGER PRIMARY KEY, name TEXT, age INTEGER,"
                    + " phone TEXT, id_card TEXT, email TEXT)");
            stmt.execute("INSERT INTO customer VALUES"
                    + " (1, '张三', 25, '13812345678', '110101199001011234', 'zhangsan@qq.com'),"
                    + " (2, '李四', 35, '13998765432', '110101198502021235', 'lisi@126.com'),"
                    + " (3, '王五', 40, '13700001111', '110101197803031236', 'wangwu@gmail.com')");
        }
    }

    @Test
    void testSelectSuccess() {
        SqlExecutorTool.Response response = sqlExecutorTool.apply(
                new SqlExecutorTool.Request("SELECT id, name, age FROM customer WHERE age > 30", dbPath));

        assertTrue(response.success());
        assertEquals(2, response.rowCount());
        assertFalse(response.truncated());
        assertEquals(List.of("id", "name", "age"), response.columns());
        assertEquals("李四", response.rows().get(0).get("name"));
        assertEquals("王五", response.rows().get(1).get("name"));
    }

    @Test
    void testSensitiveFieldMasking() {
        SqlExecutorTool.Response response = sqlExecutorTool.apply(
                new SqlExecutorTool.Request("SELECT phone, id_card, email FROM customer WHERE id = 1", dbPath));

        assertTrue(response.success());
        Map<String, Object> row = response.rows().get(0);
        assertEquals("138****5678", row.get("phone"));
        assertEquals("110101********1234", row.get("id_card"));
        assertEquals("z***@qq.com", row.get("email"));
    }

    @Test
    void testNonSelectRejected() {
        for (String sql : List.of(
                "DELETE FROM customer WHERE id = 1",
                "UPDATE customer SET age = 0",
                "INSERT INTO customer(id) VALUES (99)",
                "DROP TABLE customer")) {
            SqlExecutorTool.Response response = sqlExecutorTool.apply(
                    new SqlExecutorTool.Request(sql, dbPath));
            assertFalse(response.success(), "应拒绝: " + sql);
            assertTrue(response.message().contains("SELECT"), "提示应说明只允许SELECT: " + sql);
        }
        // 确认数据未被改动
        SqlExecutorTool.Response check = sqlExecutorTool.apply(
                new SqlExecutorTool.Request("SELECT COUNT(*) AS cnt FROM customer", dbPath));
        assertEquals(3, ((Number) check.rows().get(0).get("cnt")).intValue());
    }

    @Test
    void testMultiStatementRejected() {
        SqlExecutorTool.Response response = sqlExecutorTool.apply(
                new SqlExecutorTool.Request("SELECT * FROM customer; SELECT * FROM customer", dbPath));

        assertFalse(response.success());
        assertTrue(response.message().contains("单条"));
    }

    @Test
    void testInvalidSqlRejected() {
        SqlExecutorTool.Response response = sqlExecutorTool.apply(
                new SqlExecutorTool.Request("这不是SQL", dbPath));

        assertFalse(response.success());
    }

    @Test
    void testTruncation() throws Exception {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
             Statement stmt = conn.createStatement()) {
            for (int i = 4; i <= 60; i++) {
                stmt.execute("INSERT INTO customer(id, name, age) VALUES (" + i + ", 'n" + i + "', 20)");
            }
        }

        SqlExecutorTool.Response response = sqlExecutorTool.apply(
                new SqlExecutorTool.Request("SELECT * FROM customer", dbPath));

        assertTrue(response.success());
        assertEquals(60, response.rowCount());
        assertEquals(SqlExecutorTool.MAX_ROWS, response.rows().size());
        assertTrue(response.truncated());
    }

    @Test
    void testEndToEndNlToSqlThenExecute() {
        // 自然语言 -> SQL -> SQLite执行
        NlToSqlTool nlToSqlTool = new NlToSqlTool();
        NlToSqlTool.Response nlResponse = nlToSqlTool.apply(
                new NlToSqlTool.Request("年龄大于30", "customer"));
        assertTrue(nlResponse.success());
        assertEquals("SELECT * FROM customer WHERE age > 30", nlResponse.generatedSql());

        SqlExecutorTool.Response execResponse = sqlExecutorTool.apply(
                new SqlExecutorTool.Request(nlResponse.generatedSql(), dbPath));

        assertTrue(execResponse.success());
        assertEquals(2, execResponse.rowCount());
    }
}
