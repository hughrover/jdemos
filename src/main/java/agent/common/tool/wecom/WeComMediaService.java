package agent.common.tool.wecom;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;

@Component
public class WeComMediaService {

    private static final int MAX_ENCRYPTED_IMAGE_BYTES = WeComBotClient.MAX_IMAGE_BYTES + 16;

    private final HttpClient httpClient;
    private final Duration requestTimeout;

    public WeComMediaService(@Value("${wecom.bot.response-timeout:10000}") long responseTimeoutMillis) {
        this.requestTimeout = Duration.ofMillis(responseTimeoutMillis);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(requestTimeout)
                .build();
    }

    public WeComImageData downloadAndDecryptImage(JsonNode body) {
        String url = body.path("image").path("url").asText();
        String encodedKey = body.path("image").path("aeskey").asText();
        if (url.isBlank() || encodedKey.isBlank()) {
            throw new IllegalArgumentException("图片回调缺少 url 或 aeskey");
        }

        byte[] encrypted = download(url);
        if (encrypted.length == 0 || encrypted.length > MAX_ENCRYPTED_IMAGE_BYTES
                || encrypted.length % 16 != 0) {
            throw new IllegalArgumentException("企微加密图片大小或分块长度无效");
        }

        try {
            byte[] key = Base64.getDecoder().decode(encodedKey);
            if (key.length != 32) {
                throw new IllegalArgumentException("企微图片 aeskey 解码后必须为 32 字节");
            }
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new IvParameterSpec(Arrays.copyOf(key, 16)));
            byte[] image = removePkcs7Padding(cipher.doFinal(encrypted));
            String mediaType = detectMediaType(image);
            return new WeComImageData(image, mediaType);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("企微图片解密失败：" + e.getMessage(), e);
        }
    }

    private byte[] download(String url) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            if (!("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
                throw new IllegalArgumentException("仅支持 HTTP/HTTPS 图片地址");
            }
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(requestTimeout)
                    .GET()
                    .build();
            HttpResponse<byte[]> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("企微图片下载失败：HTTP " + response.statusCode());
            }
            return response.body();
        } catch (IOException e) {
            throw new IllegalStateException("企微图片下载失败：" + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("企微图片下载被中断", e);
        }
    }

    private byte[] removePkcs7Padding(byte[] padded) {
        if (padded.length == 0) {
            throw new IllegalArgumentException("企微图片解密结果为空");
        }
        int paddingLength = padded[padded.length - 1] & 0xff;
        if (paddingLength < 1 || paddingLength > 32 || paddingLength > padded.length) {
            throw new IllegalArgumentException("企微图片 PKCS#7 填充长度无效");
        }
        for (int i = padded.length - paddingLength; i < padded.length; i++) {
            if ((padded[i] & 0xff) != paddingLength) {
                throw new IllegalArgumentException("企微图片 PKCS#7 填充内容无效");
            }
        }
        return Arrays.copyOf(padded, padded.length - paddingLength);
    }

    private String detectMediaType(byte[] image) {
        if (image.length >= 8 && (image[0] & 0xff) == 0x89 && image[1] == 0x50
                && image[2] == 0x4e && image[3] == 0x47) {
            return "image/png";
        }
        if (image.length >= 3 && (image[0] & 0xff) == 0xff
                && (image[1] & 0xff) == 0xd8 && (image[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (image.length >= 6 && image[0] == 'G' && image[1] == 'I' && image[2] == 'F'
                && image[3] == '8') {
            return "image/gif";
        }
        throw new IllegalArgumentException("解密后的内容不是支持的 PNG、JPG/JPEG 或 GIF 图片");
    }
}
