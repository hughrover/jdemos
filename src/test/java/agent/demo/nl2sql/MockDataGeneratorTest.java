package agent.demo.nl2sql;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MockDataGenerator单元测试。
 * 依赖 data/customers.json 与 data/insurance_policies.json 的相对路径，
 * 需在项目根目录下运行（Maven surefire 默认工作目录即项目根）。
 */
class MockDataGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void testGenerate() throws Exception {
        Path dbPath = tempDir.resolve("nl2sql_test.db");
        MockDataGenerator.generate(dbPath);

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
             Statement stmt = conn.createStatement()) {

            assertEquals(1000, count(stmt, "customer"));
            assertEquals(2023, count(stmt, "policy"));
            assertTrue(count(stmt, "claim") > 0, "claim 应有数据");
            assertTrue(count(stmt, "benefit_payment") > 0, "benefit_payment 应有数据");

            // claim.policy_id 必须都能在 policy 表中找到
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT COUNT(*) FROM claim WHERE policy_id NOT IN (SELECT policy_id FROM policy)")) {
                rs.next();
                assertEquals(0, rs.getInt(1), "claim 存在无效的 policy_id");
            }

            // benefit_payment.policy_id 同理
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT COUNT(*) FROM benefit_payment WHERE policy_id NOT IN (SELECT policy_id FROM policy)")) {
                rs.next();
                assertEquals(0, rs.getInt(1), "benefit_payment 存在无效的 policy_id");
            }

            // 证件号应为 18 位
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT COUNT(*) FROM customer WHERE LENGTH(id_card) != 18")) {
                rs.next();
                assertEquals(0, rs.getInt(1), "存在非 18 位的 id_card");
            }
        }
    }

    private static int count(Statement stmt, String table) throws Exception {
        try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
