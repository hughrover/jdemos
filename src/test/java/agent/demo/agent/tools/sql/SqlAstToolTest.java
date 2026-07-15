package agent.demo.agent.tools.sql;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SqlAstTool单元测试
 */
class SqlAstToolTest {

    private SqlAstTool sqlAstTool;

    @BeforeEach
    void setUp() {
        sqlAstTool = new SqlAstTool();
    }

    @Test
    void testSimpleWhereCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest("SELECT * FROM users WHERE age > 30");
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAst());
        assertEquals("age > 30", response.whereAst());
    }

    @Test
    void testAndCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age > 30 AND city = '上海'"
        );
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAst());
        assertEquals("age > 30 AND city = '上海'", response.whereAst());
    }

    @Test
    void testOrCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age > 30 OR city = '上海'"
        );
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAst());
        assertEquals("age > 30 OR city = '上海'", response.whereAst());
    }

    @Test
    void testComplexCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE (age > 30 AND city = '上海') OR status = 'active'"
        );
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAst());
        assertEquals("(age > 30 AND city = '上海') OR status = 'active'", response.whereAst());
    }

    @Test
    void testNoWhereCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest("SELECT * FROM users");
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNull(response.whereAst());
        assertEquals("SQL解析成功，但没有WHERE条件", response.message());
    }

    @Test
    void testInvalidSql() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest("SELECT * FROM WHERE age >");
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertFalse(response.success());
        assertTrue(response.message().contains("SQL语法错误"));
    }

    @Test
    void testEmptySql() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest("");
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertFalse(response.success());
        assertEquals("SQL语句不能为空", response.message());
    }

    @Test
    void testNullSql() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest(null);
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertFalse(response.success());
        assertEquals("SQL语句不能为空", response.message());
    }

    @Test
    void testComparisonOperators() {
        // 测试大于等于
        SqlAstTool.SqlRequest request1 = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age >= 30"
        );
        SqlAstTool.SqlResponse response1 = sqlAstTool.apply(request1);
        assertTrue(response1.success());
        assertEquals("age >= 30", response1.whereAst());

        // 测试小于
        SqlAstTool.SqlRequest request2 = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age < 30"
        );
        SqlAstTool.SqlResponse response2 = sqlAstTool.apply(request2);
        assertTrue(response2.success());
        assertEquals("age < 30", response2.whereAst());

        // 测试小于等于
        SqlAstTool.SqlRequest request3 = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age <= 30"
        );
        SqlAstTool.SqlResponse response3 = sqlAstTool.apply(request3);
        assertTrue(response3.success());
        assertEquals("age <= 30", response3.whereAst());

        // 测试不等于
        SqlAstTool.SqlRequest request4 = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE status != 'inactive'"
        );
        SqlAstTool.SqlResponse response4 = sqlAstTool.apply(request4);
        assertTrue(response4.success());
        assertEquals("status != 'inactive'", response4.whereAst());
    }
}
