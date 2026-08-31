package agent.common.nl2sql;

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
 * 数据全程序化生成（固定种子），不依赖任何外部数据文件。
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
