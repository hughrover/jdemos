/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package agent.as.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SqlTools（AgentScope 适配器）单元测试：验证委托 agent.common 工具并输出 JSON。
 */
class SqlToolsTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SqlTools sqlTools;

    @BeforeEach
    void setUp() {
        sqlTools = new SqlTools();
    }

    @Test
    void testSqlAstParser() throws Exception {
        String json = sqlTools.sqlAstParser("SELECT * FROM customer WHERE age > 30");

        JsonNode node = MAPPER.readTree(json);
        assertTrue(node.get("success").asBoolean());
        assertEquals("age > 30", node.get("whereAst").asText());
    }

    @Test
    void testNlToSqlConverter() throws Exception {
        String json = sqlTools.nlToSqlConverter("年龄大于30", null);

        JsonNode node = MAPPER.readTree(json);
        assertTrue(node.get("success").asBoolean());
        assertEquals("age > 30", node.get("whereCondition").asText());
        assertNotNull(node.get("generatedSql").asText());
    }

    @Test
    void testSqlExecutorRejectsNonSelect() throws Exception {
        String json = sqlTools.sqlExecutor("DELETE FROM customer", null);

        JsonNode node = MAPPER.readTree(json);
        assertFalse(node.get("success").asBoolean());
    }

    @Test
    void testSqlExecutorSelect() throws Exception {
        String json = sqlTools.sqlExecutor("SELECT COUNT(*) AS cnt FROM customer", null);

        JsonNode node = MAPPER.readTree(json);
        assertTrue(node.get("success").asBoolean());
        assertTrue(node.get("rows").get(0).get("cnt").asInt() > 0);
    }
}
