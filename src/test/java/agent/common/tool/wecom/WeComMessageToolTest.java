package agent.common.tool.wecom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

                String chats = chatListTool.apply(new WeComChatListTool.ListRequest());
                assertTrue(chats.contains("chatId=group-chat-id | chatType=group"));
                assertTrue(chats.contains("chatId=single-user-id | chatType=single"));
                assertTrue(server.failure.get() == null, String.valueOf(server.failure.get()));
            } finally {
                client.stop();
            }
        }
    }

    private WeComBotClient newClient(boolean enabled, String endpoint) {
        return new WeComBotClient(objectMapper, enabled, "bot-id", "bot-secret", endpoint, 2_000, 2_000);
    }

    private static class FakeWeComServer implements AutoCloseable {
        private final ObjectMapper objectMapper;
        private final ServerSocket serverSocket;
        private final Thread thread;
        private final CountDownLatch sendLatch = new CountDownLatch(1);
        private final AtomicReference<JsonNode> subscribeRequest = new AtomicReference<>();
        private final AtomicReference<JsonNode> sendRequest = new AtomicReference<>();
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

        private void run() {
            try {
                socket = serverSocket.accept();
                socket.setSoTimeout(5_000);
                InputStream input = socket.getInputStream();
                OutputStream output = socket.getOutputStream();
                upgrade(input, output);
                while (!serverSocket.isClosed()) {
                    Frame frame = readFrame(input);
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
                                "chatid":"group-chat-id","chattype":"group","from":{"userid":"user-id"},
                                "msgtype":"text","text":{"content":"hello"}}}
                                """)));
                        writeFrame(output, 1, objectMapper.writeValueAsBytes(objectMapper.readTree("""
                                {"cmd":"aibot_event_callback","headers":{"req_id":"single-callback"},"body":{
                                "chattype":"single","from":{"userid":"single-user-id"},"msgtype":"event",
                                "event":{"eventtype":"enter_chat"}}}
                                """)));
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
            return new Frame(opcode, payload);
        }

        private void writeResponse(OutputStream output, JsonNode request, int code, String message)
                throws IOException {
            String response = objectMapper.createObjectNode()
                    .put("errcode", code)
                    .put("errmsg", message)
                    .toString();
            JsonNode responseNode = objectMapper.readTree(response);
            ((com.fasterxml.jackson.databind.node.ObjectNode) responseNode)
                    .set("headers", request.path("headers"));
            writeFrame(output, 1, objectMapper.writeValueAsBytes(responseNode));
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

    private record Frame(int opcode, byte[] payload) {
    }
}
