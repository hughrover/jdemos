package agent.common.tool.wecom;

import org.springframework.stereotype.Component;

import java.util.function.Function;

@Component
public class WeComImageUploadTool implements Function<WeComImageUploadTool.UploadRequest, String> {

    public static final String DESCRIPTION = "上传本地图片到企业微信智能机器人，返回有效期 3 天的 mediaId。"
            + "支持 PNG、JPG/JPEG、GIF，文件大小为 5 字节至 10 MiB。"
            + "上传后调用 wecom_send_image 可将图片发送到单聊或群聊。";

    private final WeComBotClient client;

    public WeComImageUploadTool(WeComBotClient client) {
        this.client = client;
    }

    @Override
    public String apply(UploadRequest request) {
        if (request == null || request.getImagePath() == null || request.getImagePath().isBlank()) {
            return "错误：imagePath 不能为空，请提供本地图片文件路径";
        }
        try {
            WeComMedia media = client.uploadImage(request.getImagePath().trim());
            return "图片上传成功\nmediaId：" + media.mediaId()
                    + "\ncreatedAt：" + media.createdAt()
                    + "\n有效期：3 天\n请使用 wecom_send_image 将该 mediaId 发送到目标会话";
        } catch (RuntimeException e) {
            return "错误：" + e.getMessage();
        }
    }

    public static class UploadRequest {
        private String imagePath;

        public UploadRequest() {
        }

        public UploadRequest(String imagePath) {
            this.imagePath = imagePath;
        }

        public String getImagePath() {
            return imagePath;
        }

        public void setImagePath(String imagePath) {
            this.imagePath = imagePath;
        }
    }
}
