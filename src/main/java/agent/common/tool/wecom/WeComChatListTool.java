package agent.common.tool.wecom;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Function;

@Component
public class WeComChatListTool implements Function<WeComChatListTool.ListRequest, String> {

    public static final String DESCRIPTION = "列出本次服务运行期间与企业微信智能机器人互动过的单聊和群聊。"
            + "单聊的 chatId 是用户 userid，群聊的 chatId 是群会话 chatid。"
            + "如果列表为空，请让用户先私聊机器人，或在目标群里 @机器人 后重试。";

    private final WeComBotClient client;

    public WeComChatListTool(WeComBotClient client) {
        this.client = client;
    }

    @Override
    public String apply(ListRequest request) {
        String chatType = request == null ? null : request.getChatType();
        if (chatType != null && !chatType.isBlank()
                && !"single".equalsIgnoreCase(chatType) && !"group".equalsIgnoreCase(chatType)) {
            return "错误：chatType 只能为 single、group 或留空";
        }

        List<WeComChat> chats = client.listChats().stream()
                .filter(chat -> chatType == null || chatType.isBlank()
                        || chat.chatType().equalsIgnoreCase(chatType))
                .toList();
        if (chats.isEmpty()) {
            return "暂未发现符合条件的会话。请让用户先私聊机器人，或在目标群里 @机器人；"
                    + "服务只能发现本次运行期间收到过回调的会话，不能主动枚举企业成员或群聊。";
        }

        StringBuilder result = new StringBuilder("发现 ").append(chats.size()).append(" 个会话：");
        for (WeComChat chat : chats) {
            result.append("\nchatId=").append(chat.chatId())
                    .append(" | chatType=").append(chat.chatType())
                    .append(" | 最近发消息用户=").append(chat.lastUserId())
                    .append(" | 最近活跃=").append(chat.lastSeenAt());
        }
        return result.toString();
    }

    public static class ListRequest {
        private String chatType;

        public ListRequest() {
        }

        public ListRequest(String chatType) {
            this.chatType = chatType;
        }

        public String getChatType() {
            return chatType;
        }

        public void setChatType(String chatType) {
            this.chatType = chatType;
        }
    }
}
