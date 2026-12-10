package agent.common.tool.wecom;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeComMediaServiceTest {

    @Test
    void downloadsAndDecryptsEncryptedImage() throws Exception {
        byte[] image = createPng();
        assertTrue(32 - image.length % 32 > 16);
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 1);
        }
        byte[] encrypted = encrypt(image, key);
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/image", exchange -> {
            exchange.sendResponseHeaders(200, encrypted.length);
            exchange.getResponseBody().write(encrypted);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/image";
            ObjectNode body = new ObjectMapper().createObjectNode();
            body.putObject("image").put("url", url)
                    .put("aeskey", Base64.getEncoder().encodeToString(key));

            WeComImageData result = new WeComMediaService(2_000).downloadAndDecryptImage(body);

            assertArrayEquals(image, result.content());
            assertEquals("image/png", result.mediaType());
            assertEquals(Base64.getEncoder().encodeToString(image), result.base64Content());
        } finally {
            server.stop(0);
        }
    }

    private byte[] createPng() throws Exception {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private byte[] encrypt(byte[] image, byte[] key) throws Exception {
        int paddingLength = 32 - image.length % 32;
        byte[] padded = Arrays.copyOf(image, image.length + paddingLength);
        Arrays.fill(padded, image.length, padded.length, (byte) paddingLength);
        Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                new IvParameterSpec(Arrays.copyOf(key, 16)));
        return cipher.doFinal(padded);
    }
}
