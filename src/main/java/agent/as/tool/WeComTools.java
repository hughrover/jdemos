package agent.as.tool;

import agent.common.tool.wecom.WeComChatListTool;
import agent.common.tool.wecom.WeComMessageTool;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

public class WeComTools {

    private final WeComMessageTool messageTool;
    private final WeComChatListTool chatListTool;

    public WeComTools(WeComMessageTool messageTool, WeComChatListTool chatListTool) {
        this.messageTool = messageTool;
        this.chatListTool = chatListTool;
    }

    @Tool(name = "wecom_send_markdown", description = WeComMessageTool.DESCRIPTION)
    public String sendMarkdown(
            @ToolParam(name = "chatId", description = "单聊用户 userid 或群聊 chatid") String chatId,
            @ToolParam(name = "chatType", description = "会话类型：single 或 group") String chatType,
            @ToolParam(name = "content", description = "要发送的 Markdown 消息，最长 20480 个 UTF-8 字节") String content) {
        return messageTool.apply(new WeComMessageTool.SendRequest(chatId, chatType, content));
    }

    @Tool(name = "wecom_list_chats", description = WeComChatListTool.DESCRIPTION)
    public String listChats() {
        return chatListTool.apply(new WeComChatListTool.ListRequest());
    }
}
