package agent.common.tool.wecom;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

public record WeComInboundMessage(
        String msgId,
        String reqId,
        String chatId,
        String chatType,
        String userId,
        String msgType,
        String content,
        JsonNode rawBody,
        Instant receivedAt) {

    public static WeComInboundMessage from(JsonNode frame) {
        JsonNode body = frame.path("body");
        String chatType = body.path("chattype").asText();
        String userId = body.path("from").path("userid").asText();
        String chatId = "group".equals(chatType) ? body.path("chatid").asText() : userId;
        return new WeComInboundMessage(
                body.path("msgid").asText(),
                frame.path("headers").path("req_id").asText(),
                chatId,
                chatType,
                userId,
                body.path("msgtype").asText(),
                body.path("text").path("content").asText(),
                body.deepCopy(),
                Instant.now());
    }

    public boolean isProcessableText() {
        return "text".equals(msgType)
                && !msgId.isBlank() && !reqId.isBlank() && !chatId.isBlank()
                && !content.isBlank()
                && ("single".equals(chatType) || "group".equals(chatType));
    }

    public String conversationKey() {
        return "wecom:" + chatType + ":" + chatId;
    }
}
