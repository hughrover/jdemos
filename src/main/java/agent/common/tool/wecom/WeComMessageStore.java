package agent.common.tool.wecom;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

@Component
public class WeComMessageStore {

    private final Path databasePath;

    public WeComMessageStore(@Value("${wecom.bot.store-path:data/wecom_channel.db}") String databasePath) {
        this.databasePath = Path.of(databasePath).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void initialize() {
        try {
            Path parent = databasePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法创建企微消息数据库目录：" + e.getMessage(), e);
        }
        try (Connection connection = openConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS wecom_chat (
                        chat_type TEXT NOT NULL,
                        chat_id TEXT NOT NULL,
                        last_user_id TEXT,
                        last_seen_at TEXT NOT NULL,
                        PRIMARY KEY (chat_type, chat_id)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS wecom_message (
                        msg_id TEXT PRIMARY KEY,
                        req_id TEXT NOT NULL,
                        chat_type TEXT NOT NULL,
                        chat_id TEXT NOT NULL,
                        user_id TEXT,
                        msg_type TEXT NOT NULL,
                        content TEXT,
                        raw_body TEXT NOT NULL,
                        received_at TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate(
                    "CREATE INDEX IF NOT EXISTS idx_wecom_message_chat ON wecom_message(chat_type, chat_id, received_at)");
        } catch (SQLException e) {
            throw new IllegalStateException("无法初始化企微消息数据库：" + e.getMessage(), e);
        }
    }

    public boolean saveIfAbsent(WeComInboundMessage message) {
        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try {
                int inserted = insertMessage(connection, message);
                if (inserted == 0) {
                    connection.rollback();
                    return false;
                }
                upsertChat(connection, message);
                connection.commit();
                return true;
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("保存企微消息失败：" + e.getMessage(), e);
        }
    }

    private int insertMessage(Connection connection, WeComInboundMessage message) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT OR IGNORE INTO wecom_message
                (msg_id, req_id, chat_type, chat_id, user_id, msg_type, content, raw_body, received_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            statement.setString(1, message.msgId());
            statement.setString(2, message.reqId());
            statement.setString(3, message.chatType());
            statement.setString(4, message.chatId());
            statement.setString(5, message.userId());
            statement.setString(6, message.msgType());
            statement.setString(7, message.content());
            statement.setString(8, message.rawBody().toString());
            statement.setString(9, message.receivedAt().toString());
            return statement.executeUpdate();
        }
    }

    private void upsertChat(Connection connection, WeComInboundMessage message) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO wecom_chat (chat_type, chat_id, last_user_id, last_seen_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(chat_type, chat_id) DO UPDATE SET
                    last_user_id = excluded.last_user_id,
                    last_seen_at = excluded.last_seen_at
                """)) {
            statement.setString(1, message.chatType());
            statement.setString(2, message.chatId());
            statement.setString(3, message.userId());
            statement.setString(4, message.receivedAt().toString());
            statement.executeUpdate();
        }
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + databasePath);
    }
}
