package agent.common.tool.wecom;

public record WeComImageData(byte[] content, String mediaType) {

    public String base64Content() {
        return java.util.Base64.getEncoder().encodeToString(content);
    }
}
