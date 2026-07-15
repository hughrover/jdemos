package agent.demo.agent.tools.sql;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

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

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("GT", expression.get("type"));

        Map<String, Object> left = (Map<String, Object>) expression.get("left");
        assertEquals("Column", left.get("type"));
        assertEquals("age", left.get("value"));

        Map<String, Object> right = (Map<String, Object>) expression.get("right");
        assertEquals("Literal", right.get("type"));
        assertEquals(30L, right.get("value"));
    }

    @Test
    void testAndCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age > 30 AND city = '上海'"
        );
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAst());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("And", expression.get("type"));

        Map<String, Object> left = (Map<String, Object>) expression.get("left");
        assertEquals("GT", left.get("type"));

        Map<String, Object> right = (Map<String, Object>) expression.get("right");
        assertEquals("EQ", right.get("type"));
    }

    @Test
    void testOrCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age > 30 OR city = '上海'"
        );
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAst());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("Or", expression.get("type"));
    }

    @Test
    void testComplexCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE (age > 30 AND city = '上海') OR status = 'active'"
        );
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAst());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("Or", expression.get("type"));

        Map<String, Object> andNode = (Map<String, Object>) expression.get("left");
        assertEquals("And", andNode.get("type"));
    }

    @Test
    void testNoWhereCondition() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest("SELECT * FROM users");
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNull(response.whereAst());
        assertNull(response.whereAstJson());
        assertEquals("SQL解析成功，但没有WHERE条件", response.message());
    }

    @Test
    void testInvalidSql() {
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest("SELECT * FROM WHERE age >");
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertFalse(response.success());
        assertTrue(response.message().contains("SQL语法错误"));
        assertNull(response.whereAstJson());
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

        Map<String, Object> expr1 = (Map<String, Object>) response1.whereAstJson().get("expression");
        assertEquals("GTE", expr1.get("type"));

        // 测试小于
        SqlAstTool.SqlRequest request2 = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age < 30"
        );
        SqlAstTool.SqlResponse response2 = sqlAstTool.apply(request2);
        assertTrue(response2.success());

        Map<String, Object> expr2 = (Map<String, Object>) response2.whereAstJson().get("expression");
        assertEquals("LT", expr2.get("type"));

        // 测试小于等于
        SqlAstTool.SqlRequest request3 = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age <= 30"
        );
        SqlAstTool.SqlResponse response3 = sqlAstTool.apply(request3);
        assertTrue(response3.success());

        Map<String, Object> expr3 = (Map<String, Object>) response3.whereAstJson().get("expression");
        assertEquals("LTE", expr3.get("type"));

        // 测试不等于
        SqlAstTool.SqlRequest request4 = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE status != 'inactive'"
        );
        SqlAstTool.SqlResponse response4 = sqlAstTool.apply(request4);
        assertTrue(response4.success());

        Map<String, Object> expr4 = (Map<String, Object>) response4.whereAstJson().get("expression");
        assertEquals("NEQ", expr4.get("type"));
    }

    @Test
    void testJsonNodeStructure() {
        // 测试JSON节点结构的一致性
        SqlAstTool.SqlRequest request = new SqlAstTool.SqlRequest(
            "SELECT * FROM users WHERE age > 18 AND status = 'active'"
        );
        SqlAstTool.SqlResponse response = sqlAstTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAstJson());

        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");

        // 验证根节点
        assertNotNull(expression.get("type"));
        assertNotNull(expression.get("left"));
        assertNotNull(expression.get("right"));

        // 验证左子节点（GT）
        Map<String, Object> gtNode = (Map<String, Object>) expression.get("left");
        assertEquals("GT", gtNode.get("type"));
        assertNotNull(gtNode.get("left"));
        assertNotNull(gtNode.get("right"));

        // 验证Column节点
        Map<String, Object> columnNode = (Map<String, Object>) gtNode.get("left");
        assertEquals("Column", columnNode.get("type"));
        assertNotNull(columnNode.get("value"));

        // 验证Literal节点
        Map<String, Object> literalNode = (Map<String, Object>) gtNode.get("right");
        assertEquals("Literal", literalNode.get("type"));
        assertNotNull(literalNode.get("value"));
    }
}
