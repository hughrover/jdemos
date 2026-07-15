package agent.demo.agent.tools.nl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * NlToSqlTool单元测试
 */
class NlToSqlToolTest {

    private NlToSqlTool nlToSqlTool;

    @BeforeEach
    void setUp() {
        nlToSqlTool = new NlToSqlTool();
    }

    @Test
    void testSimpleGreaterThan() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.generatedSql());
        assertEquals("age > 30", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("GT", expression.get("type"));
    }

    @Test
    void testSimpleEquals() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("城市是上海");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.generatedSql());
        assertEquals("city = '上海'", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("EQ", expression.get("type"));
    }

    @Test
    void testSimpleNotEquals() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("状态不是无效");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.generatedSql());
        assertEquals("status != '无效'", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("NEQ", expression.get("type"));
    }

    @Test
    void testAndWithQie() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30且城市是上海");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age > 30 AND city = '上海'", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("And", expression.get("type"));
    }

    @Test
    void testAndWithBingqie() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30并且城市是上海");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age > 30 AND city = '上海'", response.whereCondition());
    }

    @Test
    void testAndWithHe() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30和城市是上海");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age > 30 AND city = '上海'", response.whereCondition());
    }

    @Test
    void testOrWithHuo() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30或城市是上海");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age > 30 OR city = '上海'", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("Or", expression.get("type"));
    }

    @Test
    void testOrWithHuozhe() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30或者城市是上海");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age > 30 OR city = '上海'", response.whereCondition());
    }

    @Test
    void testLessThan() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄小于30");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age < 30", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("LT", expression.get("type"));
    }

    @Test
    void testGreaterThanOrEqual() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于等于30");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age >= 30", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("GTE", expression.get("type"));
    }

    @Test
    void testLessThanOrEqual() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄小于等于30");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age <= 30", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("LTE", expression.get("type"));
    }

    @Test
    void testAlternativeFieldNames() {
        // 测试"岁数"映射到"age"
        NlToSqlTool.Request request1 = new NlToSqlTool.Request("岁数大于30");
        NlToSqlTool.Response response1 = nlToSqlTool.apply(request1);
        assertTrue(response1.success());
        assertEquals("age > 30", response1.whereCondition());

        // 测试"所在城市"映射到"city"
        NlToSqlTool.Request request2 = new NlToSqlTool.Request("所在城市是上海");
        NlToSqlTool.Response response2 = nlToSqlTool.apply(request2);
        assertTrue(response2.success());
        assertEquals("city = '上海'", response2.whereCondition());
    }

    @Test
    void testAlternativeOperatorWords() {
        // 测试"超过"
        NlToSqlTool.Request request1 = new NlToSqlTool.Request("年龄超过30");
        NlToSqlTool.Response response1 = nlToSqlTool.apply(request1);
        assertTrue(response1.success());
        assertEquals("age > 30", response1.whereCondition());

        // 测试"低于"
        NlToSqlTool.Request request2 = new NlToSqlTool.Request("年龄低于30");
        NlToSqlTool.Response response2 = nlToSqlTool.apply(request2);
        assertTrue(response2.success());
        assertEquals("age < 30", response2.whereCondition());
    }

    @Test
    void testEmptyInput() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertFalse(response.success());
        assertEquals("查询条件不能为空", response.message());
    }

    @Test
    void testNullInput() {
        NlToSqlTool.Request request = new NlToSqlTool.Request(null);
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertFalse(response.success());
        assertEquals("查询条件不能为空", response.message());
    }

    @Test
    void testUnrecognizedInput() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("查询所有用户");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertFalse(response.success());
        assertTrue(response.message().contains("无法识别"));
    }

    @Test
    void testUnrecognizedField() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("身高大于180");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertFalse(response.success());
        assertNull(response.whereCondition());
    }

    @Test
    void testComplexQuery() {
        NlToSqlTool.Request request = new NlToSqlTool.Request(
            "年龄大于30且城市是上海或者职业是工程师"
        );
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("age > 30 AND city = '上海' OR occupation = '工程师'", response.whereCondition());

        // 验证JSON格式
        assertNotNull(response.whereAstJson());
        Map<String, Object> expression = (Map<String, Object>) response.whereAstJson().get("expression");
        assertEquals("Or", expression.get("type"));
    }

    @Test
    void testSqlGeneration() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30且城市是上海");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertEquals("SELECT * FROM users WHERE age > 30 AND city = '上海'", response.generatedSql());
    }

    @Test
    void testAstOutput() {
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30且城市是上海");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.whereAst());
        assertEquals("age > 30 AND city = '上海'", response.whereAst());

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
    void testJsonNodeStructure() {
        // 测试JSON节点结构的一致性
        NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于18且状态是活跃");
        NlToSqlTool.Response response = nlToSqlTool.apply(request);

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
        assertEquals("age", columnNode.get("value"));

        // 验证Literal节点
        Map<String, Object> literalNode = (Map<String, Object>) gtNode.get("right");
        assertEquals("Literal", literalNode.get("type"));
        assertEquals(18L, literalNode.get("value"));
    }
}
