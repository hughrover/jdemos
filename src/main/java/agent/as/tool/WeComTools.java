package agent.as.tool;

import agent.common.tool.wecom.WeComChatListTool;
import agent.common.tool.wecom.WeComImageSendTool;
import agent.common.tool.wecom.WeComImageUploadTool;
import agent.common.tool.wecom.WeComMessageTool;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

public class WeComTools {

    private final WeComMessageTool messageTool;
    private final WeComChatListTool chatListTool;
    private final WeComImageUploadTool imageUploadTool;
    private final WeComImageSendTool imageSendTool;

    public WeComTools(WeComMessageTool messageTool, WeComChatListTool chatListTool,
                      WeComImageUploadTool imageUploadTool, WeComImageSendTool imageSendTool) {
        this.messageTool = messageTool;
        this.chatListTool = chatListTool;
        this.imageUploadTool = imageUploadTool;
        this.imageSendTool = imageSendTool;
    }

    @Tool(name = "wecom_send_markdown", description = WeComMessageTool.DESCRIPTION)
    public String sendMarkdown(
            @ToolParam(name = "chatId", description = "单聊用户 userid 或群聊 chatid") String chatId,
            @ToolParam(name = "chatType", description = "会话类型：single 或 group") String chatType,
            @ToolParam(name = "content", description = "要发送的 Markdown 消息，最长 20480 个 UTF-8 字节") String content) {
        return messageTool.apply(new WeComMessageTool.SendRequest(chatId, chatType, content));
    }

    @Tool(name = "wecom_upload_image", description = WeComImageUploadTool.DESCRIPTION)
    public String uploadImage(
            @ToolParam(name = "imagePath", description = "本地 PNG、JPG/JPEG 或 GIF 图片路径") String imagePath) {
        return imageUploadTool.apply(new WeComImageUploadTool.UploadRequest(imagePath));
    }

    @Tool(name = "wecom_send_image", description = WeComImageSendTool.DESCRIPTION)
    public String sendImage(
            @ToolParam(name = "chatId", description = "单聊用户 userid 或群聊 chatid") String chatId,
            @ToolParam(name = "chatType", description = "会话类型：single 或 group") String chatType,
            @ToolParam(name = "mediaId", description = "wecom_upload_image 返回的图片 mediaId") String mediaId) {
        return imageSendTool.apply(new WeComImageSendTool.SendRequest(chatId, chatType, mediaId));
    }

    @Tool(name = "wecom_list_chats", description = WeComChatListTool.DESCRIPTION)
    public String listChats() {
        return chatListTool.apply(new WeComChatListTool.ListRequest());
    }
}
