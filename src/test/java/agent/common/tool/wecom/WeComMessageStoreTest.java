package agent.common.tool.wecom;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeComMessageStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void persistsMessageAndChatOnlyOnce() throws Exception {
        Path database = tempDir.resolve("wecom.db");
        WeComMessageStore store = new WeComMessageStore(database.toString());
        store.initialize();
        WeComInboundMessage message = new WeComInboundMessage(
                "msg-1", "req-1", "group-chat", "group", "user-1", "text", "hello",
                new ObjectMapper().readTree("{\"msgid\":\"msg-1\",\"chatid\":\"group-chat\"}"),
                Instant.parse("2026-12-10T00:00:00Z"));

        assertTrue(store.saveIfAbsent(message));
        assertFalse(store.saveIfAbsent(message));

        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database);
             Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM wecom_message")) {
                result.next();
                assertEquals(1, result.getInt(1));
            }
            try (ResultSet result = statement.executeQuery(
                    "SELECT chat_id, last_user_id FROM wecom_chat WHERE chat_type = 'group'")) {
                result.next();
                assertEquals("group-chat", result.getString(1));
                assertEquals("user-1", result.getString(2));
            }
        }
    }
}
