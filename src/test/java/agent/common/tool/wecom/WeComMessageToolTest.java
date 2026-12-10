package agent.common.tool.wecom;

import agent.as.wecom.WeComAutoReplyService;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.harness.agent.HarnessAgent;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WeComMessageToolTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void validatesSendRequest() {
        WeComBotClient client = newClient(false, "ws://127.0.0.1:1");
        WeComMessageTool tool = new WeComMessageTool(client);

        assertTrue(tool.apply(new WeComMessageTool.SendRequest(null, "group", "hello"))
                .contains("chatId 不能为空"));
        assertTrue(tool.apply(new WeComMessageTool.SendRequest("chat", "unknown", "hello"))
                .contains("chatType"));
        assertTrue(tool.apply(new WeComMessageTool.SendRequest("chat", "group", " "))
                .contains("content 不能为空"));
        assertTrue(tool.apply(new WeComMessageTool.SendRequest("chat", "group", "hello"))
                .contains("WECOM_BOT_ENABLED"));
        client.stop();
    }

    @Test
    void rejectsOversizedMarkdownBeforeConnecting() {
        WeComBotClient client = newClient(true, "ws://127.0.0.1:1");
        WeComMessageTool tool = new WeComMessageTool(client);

        String result = tool.apply(new WeComMessageTool.SendRequest(
                "chat", "group", "x".repeat(WeComBotClient.MAX_MARKDOWN_BYTES + 1)));

        assertTrue(result.contains("20480"));
        client.stop();
    }

    @Test
    void validatesImageRequests() {
        WeComBotClient client = newClient(false, "ws://127.0.0.1:1");
        WeComImageUploadTool uploadTool = new WeComImageUploadTool(client);
        WeComImageSendTool sendTool = new WeComImageSendTool(client);

        assertTrue(uploadTool.apply(new WeComImageUploadTool.UploadRequest(" "))
                .contains("imagePath 不能为空"));
        assertTrue(sendTool.apply(new WeComImageSendTool.SendRequest("chat", "group", " "))
                .contains("mediaId 不能为空"));
        assertTrue(sendTool.apply(new WeComImageSendTool.SendRequest("chat", "unknown", "media"))
                .contains("chatType"));
        assertTrue(sendTool.apply(new WeComImageSendTool.SendRequest("chat", "group", "media"))
                .contains("WECOM_BOT_ENABLED"));
        client.stop();
    }

    @Test
    void collectsSingleAndGroupChatIdsFromCallbacks() {
        WeComBotClient client = newClient(false, "ws://127.0.0.1:1");
        client.handleFrame("""
                {"cmd":"aibot_msg_callback","headers":{"req_id":"callback-1"},"body":{
                "chatid":"group-chat-id","chattype":"group","from":{"userid":"user-id"},
                "msgtype":"text","text":{"content":"hello"}}}
                """);
        client.handleFrame("""
                {"cmd":"aibot_event_callback","headers":{"req_id":"callback-2"},"body":{
                "chattype":"single","from":{"userid":"single-user-id"},"msgtype":"event",
                "event":{"eventtype":"enter_chat"}}}
                """);

        WeComChatListTool tool = new WeComChatListTool(client);
        String result = tool.apply(new WeComChatListTool.ListRequest());

        assertTrue(result.contains("chatId=group-chat-id | chatType=group"));
        assertTrue(result.contains("chatId=single-user-id | chatType=single"));
        client.stop();
    }

    @Test
    void logsCompleteCallbackJsonWithoutDecryption() {
        WeComBotClient client = newClient(false, "ws://127.0.0.1:1");
        Logger logger = (Logger) LoggerFactory.getLogger(WeComBotClient.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            client.handleFrame("""
                    {"cmd":"aibot_msg_callback","headers":{"req_id":"text-callback"},"body":{
                    "msgid":"message-id","chatid":"group-chat-id","chattype":"group",
                    "from":{"userid":"user-id"},"msgtype":"text",
                    "text":{"content":"完整文本内容"}}}
                    """);
            client.handleFrame("""
                    {"cmd":"aibot_msg_callback","headers":{"req_id":"image-callback"},"body":{
                    "msgid":"image-message-id","chattype":"single","from":{"userid":"user-id"},
                    "msgtype":"image","image":{"url":"https://example.test/image",
                    "aeskey":"image-aes-key"}}}
                    """);

            String logs = String.join("\n", appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage).toList());
            assertTrue(logs.contains("Received WeCom callback (plaintext)"), logs);
            assertTrue(logs.contains("完整文本内容"), logs);
            assertTrue(logs.contains("message-id"), logs);
            assertTrue(logs.contains("https://example.test/image"), logs);
            assertTrue(logs.contains("image-aes-key"), logs);
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            client.stop();
        }
    }

    @Test
    void dispatchesTextAndImageCallbacks() {
        WeComBotClient client = newClient(false, "ws://127.0.0.1:1");
        AtomicReference<WeComInboundMessage> received = new AtomicReference<>();
        client.setMessageListener(received::set);
        client.handleFrame("""
                {"cmd":"aibot_msg_callback","headers":{"req_id":"text-callback"},"body":{
                "msgid":"text-id","chatid":"group-chat","chattype":"group",
                "from":{"userid":"user-id"},"msgtype":"text","text":{"content":"hello"}}}
                """);

        assertEquals("text-id", received.get().msgId());
        assertEquals("text-callback", received.get().reqId());
        assertEquals("wecom:group:group-chat", received.get().conversationKey());
        client.handleFrame("""
                {"cmd":"aibot_msg_callback","headers":{"req_id":"image-callback"},"body":{
                "msgid":"image-id","chattype":"single","from":{"userid":"user-id"},
                "msgtype":"image","image":{"url":"https://example.test/image","aeskey":"key"}}}
                """);
        assertEquals("image-id", received.get().msgId());
        assertEquals("[图片]", received.get().content());
        assertTrue(received.get().isProcessableImage());
        client.stop();
    }

    @Test
    void subscribesAndSendsMarkdownThroughRealWebSocket() throws Exception {
        try (FakeWeComServer server = new FakeWeComServer(objectMapper)) {
            WeComBotClient client = newClient(true, server.endpoint());
            WeComMessageTool messageTool = new WeComMessageTool(client);
            WeComChatListTool chatListTool = new WeComChatListTool(client);
            client.start();
            try {
                String result = messageTool.apply(new WeComMessageTool.SendRequest(
                        "group-chat-id", "group", "**测试消息**"));

                assertTrue(result.contains("发送成功"), result);
                assertTrue(server.awaitSendRequest());
                assertEquals("bot-id", server.subscribeRequest.get().path("body").path("bot_id").asText());
                assertEquals("bot-secret", server.subscribeRequest.get().path("body").path("secret").asText());
                JsonNode sendRequest = server.sendRequest.get();
                assertEquals("aibot_send_msg", sendRequest.path("cmd").asText());
                assertEquals("group-chat-id", sendRequest.path("body").path("chatid").asText());
                assertEquals(2, sendRequest.path("body").path("chat_type").asInt());
                assertEquals("markdown", sendRequest.path("body").path("msgtype").asText());
                assertEquals("**测试消息**",
                        sendRequest.path("body").path("markdown").path("content").asText());
                assertNotNull(sendRequest.path("headers").path("req_id").asText());

                client.respondMarkdown("group-callback", "被动回复");
                assertTrue(server.awaitRespondRequest());
                JsonNode respondRequest = server.respondRequest.get();
                assertEquals("aibot_respond_msg", respondRequest.path("cmd").asText());
                assertEquals("group-callback", respondRequest.path("headers").path("req_id").asText());
                assertEquals("被动回复",
                        respondRequest.path("body").path("markdown").path("content").asText());

                String chats = chatListTool.apply(new WeComChatListTool.ListRequest());
                assertTrue(chats.contains("chatId=group-chat-id | chatType=group"));
                assertTrue(chats.contains("chatId=single-user-id | chatType=single"));
                assertTrue(server.failure.get() == null, String.valueOf(server.failure.get()));
            } finally {
                client.stop();
            }
        }
    }

    @Test
    void automaticallyRepliesToIncomingTextThroughRealWebSocket() throws Exception {
        try (FakeWeComServer server = new FakeWeComServer(objectMapper)) {
            WeComBotClient client = newClient(true, server.endpoint());
            WeComMessageStore messageStore = mock(WeComMessageStore.class);
            when(messageStore.saveIfAbsent(any())).thenReturn(true);
            HarnessAgent agent = mock(HarnessAgent.class);
            HarnessAgent visionAgent = mock(HarnessAgent.class);
            WeComMediaService mediaService = mock(WeComMediaService.class);
            when(agent.call(any(Msg.class), any(RuntimeContext.class))).thenReturn(
                    Mono.just(Msg.builder().role(MsgRole.ASSISTANT).textContent("自动回复内容").build()));
            WeComAutoReplyService service = new WeComAutoReplyService(client, messageStore, agent,
                    visionAgent, mediaService, true, 5, "分析图片");
            service.start();
            try {
                client.start();

                assertTrue(server.awaitRespondRequest());
                JsonNode response = server.respondRequest.get();
                assertEquals("aibot_respond_msg", response.path("cmd").asText());
                assertEquals("group-callback", response.path("headers").path("req_id").asText());
                assertEquals("markdown", response.path("body").path("msgtype").asText());
                assertEquals("自动回复内容",
                        response.path("body").path("markdown").path("content").asText());
                assertTrue(server.failure.get() == null, String.valueOf(server.failure.get()));
            } finally {
                service.stop();
                client.stop();
            }
        }
    }

    @Test
    void uploadsChunksAndForwardsImageThroughRealWebSocket() throws Exception {
        byte[] image = new byte[WeComBotClient.MEDIA_CHUNK_BYTES + 257];
        for (int i = 0; i < image.length; i++) {
            image[i] = (byte) (i * 31);
        }
        Path imagePath = Files.createTempFile("wecom-image-test", ".png");
        try {
            Files.write(imagePath, image);
            try (FakeWeComServer server = new FakeWeComServer(objectMapper)) {
                WeComBotClient client = newClient(true, server.endpoint());
                WeComImageUploadTool uploadTool = new WeComImageUploadTool(client);
                WeComImageSendTool sendTool = new WeComImageSendTool(client);
                client.start();
                try {
                    String uploadResult = uploadTool.apply(
                            new WeComImageUploadTool.UploadRequest(imagePath.toString()));
                    assertTrue(uploadResult.contains("mediaId：image-media-id"), uploadResult);

                    String sendResult = sendTool.apply(new WeComImageSendTool.SendRequest(
                            "single-user-id", "single", "image-media-id"));
                    assertTrue(sendResult.contains("图片发送成功"), sendResult);
                    assertTrue(server.awaitSendRequest());

                    JsonNode initRequest = server.uploadInitRequest.get();
                    assertEquals("aibot_upload_media_init", initRequest.path("cmd").asText());
                    assertEquals("image", initRequest.path("body").path("type").asText());
                    assertEquals(image.length, initRequest.path("body").path("total_size").asInt());
                    assertEquals(2, initRequest.path("body").path("total_chunks").asInt());
                    assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(image)),
                            initRequest.path("body").path("md5").asText());

                    assertEquals(2, server.uploadChunkRequests.size());
                    ByteArrayOutputStream receivedImage = new ByteArrayOutputStream();
                    for (int i = 0; i < 2; i++) {
                        JsonNode chunk = server.uploadChunkRequests.get(i);
                        assertEquals("upload-id", chunk.path("body").path("upload_id").asText());
                        assertEquals(i, chunk.path("body").path("chunk_index").asInt());
                        receivedImage.writeBytes(Base64.getDecoder().decode(
                                chunk.path("body").path("base64_data").asText()));
                    }
                    assertArrayEquals(image, receivedImage.toByteArray());
                    assertEquals("upload-id",
                            server.uploadFinishRequest.get().path("body").path("upload_id").asText());

                    JsonNode sendRequest = server.sendRequest.get();
                    assertEquals("aibot_send_msg", sendRequest.path("cmd").asText());
                    assertEquals("single-user-id", sendRequest.path("body").path("chatid").asText());
                    assertEquals(1, sendRequest.path("body").path("chat_type").asInt());
                    assertEquals("image", sendRequest.path("body").path("msgtype").asText());
                    assertEquals("image-media-id",
                            sendRequest.path("body").path("image").path("media_id").asText());
                    assertTrue(server.failure.get() == null, String.valueOf(server.failure.get()));
                } finally {
                    client.stop();
                }
            }
        } finally {
            Files.deleteIfExists(imagePath);
        }
    }

    private WeComBotClient newClient(boolean enabled, String endpoint) {
        return new WeComBotClient(objectMapper, enabled, "bot-id", "bot-secret", endpoint, 2_000, 5_000);
    }

    private static class FakeWeComServer implements AutoCloseable {
        private final ObjectMapper objectMapper;
        private final ServerSocket serverSocket;
        private final Thread thread;
        private final CountDownLatch sendLatch = new CountDownLatch(1);
        private final CountDownLatch respondLatch = new CountDownLatch(1);
        private final AtomicReference<JsonNode> subscribeRequest = new AtomicReference<>();
        private final AtomicReference<JsonNode> sendRequest = new AtomicReference<>();
        private final AtomicReference<JsonNode> respondRequest = new AtomicReference<>();
        private final AtomicReference<JsonNode> uploadInitRequest = new AtomicReference<>();
        private final AtomicReference<JsonNode> uploadFinishRequest = new AtomicReference<>();
        private final List<JsonNode> uploadChunkRequests = new CopyOnWriteArrayList<>();
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private volatile Socket socket;

        private FakeWeComServer(ObjectMapper objectMapper) throws IOException {
            this.objectMapper = objectMapper;
            this.serverSocket = new ServerSocket(0);
            this.thread = new Thread(this::run, "fake-wecom-server");
            this.thread.start();
        }

        private String endpoint() {
            return "ws://127.0.0.1:" + serverSocket.getLocalPort();
        }

        private boolean awaitSendRequest() throws InterruptedException {
            return sendLatch.await(3, TimeUnit.SECONDS);
        }

        private boolean awaitRespondRequest() throws InterruptedException {
            return respondLatch.await(3, TimeUnit.SECONDS);
        }

        private void run() {
            try {
                socket = serverSocket.accept();
                socket.setSoTimeout(5_000);
                InputStream input = socket.getInputStream();
                OutputStream output = socket.getOutputStream();
                upgrade(input, output);
                while (!serverSocket.isClosed()) {
                    Frame frame = readMessage(input);
                    if (frame.opcode() == 8) {
                        writeFrame(output, 8, new byte[0]);
                        break;
                    }
                    if (frame.opcode() != 1) {
                        continue;
                    }
                    JsonNode request = objectMapper.readTree(frame.payload());
                    String command = request.path("cmd").asText();
                    if ("aibot_subscribe".equals(command)) {
                        subscribeRequest.set(request);
                        writeResponse(output, request, 0, "ok");
                        writeFrame(output, 1, objectMapper.writeValueAsBytes(objectMapper.readTree("""
                                {"cmd":"aibot_msg_callback","headers":{"req_id":"group-callback"},"body":{
                                "msgid":"group-message-id","chatid":"group-chat-id","chattype":"group","from":{"userid":"user-id"},
                                "msgtype":"text","text":{"content":"hello"}}}
                                """)));
                        writeFrame(output, 1, objectMapper.writeValueAsBytes(objectMapper.readTree("""
                                {"cmd":"aibot_event_callback","headers":{"req_id":"single-callback"},"body":{
                                "chattype":"single","from":{"userid":"single-user-id"},"msgtype":"event",
                                "event":{"eventtype":"enter_chat"}}}
                                """)));
                    } else if ("aibot_upload_media_init".equals(command)) {
                        uploadInitRequest.set(request);
                        ObjectNode responseBody = objectMapper.createObjectNode();
                        responseBody.put("upload_id", "upload-id");
                        writeResponse(output, request, 0, "ok", responseBody);
                    } else if ("aibot_upload_media_chunk".equals(command)) {
                        uploadChunkRequests.add(request);
                        writeResponse(output, request, 0, "ok");
                    } else if ("aibot_upload_media_finish".equals(command)) {
                        uploadFinishRequest.set(request);
                        ObjectNode responseBody = objectMapper.createObjectNode();
                        responseBody.put("type", "image");
                        responseBody.put("media_id", "image-media-id");
                        responseBody.put("created_at", 1_700_000_000L);
                        writeResponse(output, request, 0, "ok", responseBody);
                    } else if ("aibot_respond_msg".equals(command)) {
                        respondRequest.set(request);
                        writeResponse(output, request, 0, "ok");
                        respondLatch.countDown();
                    } else if ("aibot_send_msg".equals(command)) {
                        sendRequest.set(request);
                        writeResponse(output, request, 0, "ok");
                        sendLatch.countDown();
                    } else if ("ping".equals(command)) {
                        writeResponse(output, request, 0, "ok");
                    }
                }
            } catch (Throwable e) {
                if (!serverSocket.isClosed()) {
                    failure.set(e);
                }
            }
        }

        private void upgrade(InputStream input, OutputStream output) throws Exception {
            String headers = readHttpHeaders(input);
            String key = null;
            for (String line : headers.split("\\r\\n")) {
                if (line.toLowerCase().startsWith("sec-websocket-key:")) {
                    key = line.substring(line.indexOf(':') + 1).trim();
                }
            }
            if (key == null) {
                throw new IOException("Missing Sec-WebSocket-Key");
            }
            String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                    .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11")
                            .getBytes(StandardCharsets.US_ASCII)));
            output.write(("HTTP/1.1 101 Switching Protocols\r\n"
                    + "Upgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Accept: " + accept + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            output.flush();
        }

        private String readHttpHeaders(InputStream input) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            int matched = 0;
            while (matched < 4) {
                int value = input.read();
                if (value < 0) {
                    throw new EOFException("Incomplete HTTP upgrade");
                }
                bytes.write(value);
                int expected = switch (matched) {
                    case 0, 2 -> '\r';
                    default -> '\n';
                };
                matched = value == expected ? matched + 1 : 0;
            }
            return bytes.toString(StandardCharsets.US_ASCII);
        }

        private Frame readMessage(InputStream input) throws IOException {
            Frame first = readFrame(input);
            if (first.finished()) {
                return first;
            }
            ByteArrayOutputStream message = new ByteArrayOutputStream();
            message.writeBytes(first.payload());
            Frame continuation = readFrame(input);
            while (!continuation.finished()) {
                if (continuation.opcode() != 0) {
                    throw new IOException("Expected a WebSocket continuation frame");
                }
                message.writeBytes(continuation.payload());
                continuation = readFrame(input);
            }
            if (continuation.opcode() != 0) {
                throw new IOException("Expected a final WebSocket continuation frame");
            }
            message.writeBytes(continuation.payload());
            return new Frame(first.opcode(), message.toByteArray(), true);
        }

        private Frame readFrame(InputStream input) throws IOException {
            int first = input.read();
            int second = input.read();
            if (first < 0 || second < 0) {
                throw new EOFException("WebSocket closed");
            }
            int opcode = first & 0x0f;
            long length = second & 0x7f;
            if (length == 126) {
                length = (long) readRequired(input) << 8 | readRequired(input);
            } else if (length == 127) {
                length = 0;
                for (int i = 0; i < 8; i++) {
                    length = length << 8 | readRequired(input);
                }
            }
            boolean masked = (second & 0x80) != 0;
            byte[] mask = masked ? input.readNBytes(4) : new byte[4];
            if (masked && mask.length != 4) {
                throw new EOFException("Incomplete WebSocket mask");
            }
            byte[] payload = input.readNBytes(Math.toIntExact(length));
            if (payload.length != length) {
                throw new EOFException("Incomplete WebSocket payload");
            }
            if (masked) {
                for (int i = 0; i < payload.length; i++) {
                    payload[i] ^= mask[i % 4];
                }
            }
            return new Frame(opcode, payload, (first & 0x80) != 0);
        }

        private void writeResponse(OutputStream output, JsonNode request, int code, String message)
                throws IOException {
            writeResponse(output, request, code, message, null);
        }

        private void writeResponse(OutputStream output, JsonNode request, int code, String message,
                                   JsonNode body) throws IOException {
            ObjectNode response = objectMapper.createObjectNode();
            response.set("headers", request.path("headers"));
            response.put("errcode", code);
            response.put("errmsg", message);
            if (body != null) {
                response.set("body", body);
            }
            writeFrame(output, 1, objectMapper.writeValueAsBytes(response));
        }

        private synchronized void writeFrame(OutputStream output, int opcode, byte[] payload)
                throws IOException {
            output.write(0x80 | opcode);
            if (payload.length < 126) {
                output.write(payload.length);
            } else if (payload.length <= 0xffff) {
                output.write(126);
                output.write(payload.length >>> 8);
                output.write(payload.length);
            } else {
                output.write(127);
                for (int shift = 56; shift >= 0; shift -= 8) {
                    output.write((int) ((long) payload.length >>> shift) & 0xff);
                }
            }
            output.write(payload);
            output.flush();
        }

        private int readRequired(InputStream input) throws IOException {
            int value = input.read();
            if (value < 0) {
                throw new EOFException("Incomplete WebSocket frame");
            }
            return value;
        }

        @Override
        public void close() throws Exception {
            if (socket != null) {
                socket.close();
            }
            serverSocket.close();
            thread.join(1_000);
        }
    }

    private record Frame(int opcode, byte[] payload, boolean finished) {
    }
}
