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
        String msgType = body.path("msgtype").asText();
        String content = "text".equals(msgType)
                ? body.path("text").path("content").asText()
                : "image".equals(msgType) ? "[图片]" : "";
        return new WeComInboundMessage(
                body.path("msgid").asText(),
                frame.path("headers").path("req_id").asText(),
                chatId,
                chatType,
                userId,
                msgType,
                content,
                body.deepCopy(),
                Instant.now());
    }

    public boolean isProcessable() {
        return isProcessableText() || isProcessableImage();
    }

    public boolean isProcessableText() {
        return "text".equals(msgType)
                && hasRequiredFields()
                && !content.isBlank();
    }

    public boolean isProcessableImage() {
        return "image".equals(msgType)
                && hasRequiredFields()
                && !rawBody.path("image").path("url").asText().isBlank()
                && !rawBody.path("image").path("aeskey").asText().isBlank();
    }

    private boolean hasRequiredFields() {
        return !msgId.isBlank() && !reqId.isBlank() && !chatId.isBlank()
                && ("single".equals(chatType) || "group".equals(chatType));
    }

    public String conversationKey() {
        return "wecom:" + chatType + ":" + chatId;
    }
}
