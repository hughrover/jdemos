package agent.common.tool.wecom;

import org.springframework.stereotype.Component;

import java.util.function.Function;

@Component
public class WeComMessageTool implements Function<WeComMessageTool.SendRequest, String> {

    public static final String DESCRIPTION = "向企业微信智能机器人的单聊或群聊主动发送 Markdown 消息。"
            + "chatId 单聊填用户 userid，群聊填回调中的 chatid；chatType 只能为 single 或 group。"
            + "可先调用 wecom_list_chats 获取近期与机器人互动过的会话。";

    private final WeComBotClient client;

    public WeComMessageTool(WeComBotClient client) {
        this.client = client;
    }

    @Override
    public String apply(SendRequest request) {
        if (request == null || isBlank(request.getChatId())) {
            return "错误：chatId 不能为空，请先调用 wecom_list_chats 获取会话 ID";
        }
        if (!"single".equalsIgnoreCase(request.getChatType())
                && !"group".equalsIgnoreCase(request.getChatType())) {
            return "错误：chatType 必须为 single（单聊）或 group（群聊）";
        }
        if (isBlank(request.getContent())) {
            return "错误：消息内容 content 不能为空";
        }

        String chatType = request.getChatType().toLowerCase();
        try {
            String requestId = client.sendMarkdown(
                    request.getChatId().trim(), chatType, request.getContent());
            return "企微消息发送成功\n会话ID：" + request.getChatId().trim()
                    + "\n会话类型：" + chatType + "\n请求ID：" + requestId;
        } catch (RuntimeException e) {
            return "错误：" + e.getMessage();
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public static class SendRequest {
        private String chatId;
        private String chatType;
        private String content;

        public SendRequest() {
        }

        public SendRequest(String chatId, String chatType, String content) {
            this.chatId = chatId;
            this.chatType = chatType;
            this.content = content;
        }

        public String getChatId() {
            return chatId;
        }

        public void setChatId(String chatId) {
            this.chatId = chatId;
        }

        public String getChatType() {
            return chatType;
        }

        public void setChatType(String chatType) {
            this.chatType = chatType;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }
    }
}
