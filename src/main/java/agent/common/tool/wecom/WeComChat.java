package agent.common.tool.wecom;

import java.time.Instant;

public record WeComChat(
        String chatId,
        String chatType,
        String lastUserId,
        Instant lastSeenAt) {
}
