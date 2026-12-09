package agent.common.tool.wecom;

import org.springframework.stereotype.Component;

import java.util.function.Function;

@Component
public class WeComImageSendTool implements Function<WeComImageSendTool.SendRequest, String> {

    public static final String DESCRIPTION = "将已上传图片的 mediaId 通过企业微信智能机器人发送到单聊或群聊。"
            + "chatId 单聊填用户 userid，群聊填回调中的 chatid；chatType 只能为 single 或 group。"
            + "本地图片请先调用 wecom_upload_image 获取 mediaId。";

    private final WeComBotClient client;

    public WeComImageSendTool(WeComBotClient client) {
        this.client = client;
    }

    @Override
    public String apply(SendRequest request) {
        if (request == null || isBlank(request.getMediaId())) {
            return "错误：mediaId 不能为空，请先调用 wecom_upload_image 上传图片";
        }
        if (isBlank(request.getChatId())) {
            return "错误：chatId 不能为空，请先调用 wecom_list_chats 获取会话 ID";
        }
        if (!"single".equalsIgnoreCase(request.getChatType())
                && !"group".equalsIgnoreCase(request.getChatType())) {
            return "错误：chatType 必须为 single（单聊）或 group（群聊）";
        }

        String chatType = request.getChatType().toLowerCase();
        try {
            String requestId = client.sendImage(request.getChatId().trim(), chatType,
                    request.getMediaId().trim());
            return "企微图片发送成功\n会话ID：" + request.getChatId().trim()
                    + "\n会话类型：" + chatType + "\nmediaId：" + request.getMediaId().trim()
                    + "\n请求ID：" + requestId;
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
        private String mediaId;

        public SendRequest() {
        }

        public SendRequest(String chatId, String chatType, String mediaId) {
            this.chatId = chatId;
            this.chatType = chatType;
            this.mediaId = mediaId;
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

        public String getMediaId() {
            return mediaId;
        }

        public void setMediaId(String mediaId) {
            this.mediaId = mediaId;
        }
    }
}
