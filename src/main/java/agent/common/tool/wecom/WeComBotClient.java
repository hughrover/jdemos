package agent.common.tool.wecom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@Component
public class WeComBotClient {

    public static final int MAX_MARKDOWN_BYTES = 20_480;
    public static final int MAX_IMAGE_BYTES = 10 * 1024 * 1024;
    public static final int MEDIA_CHUNK_BYTES = 512 * 1024;

    private static final int MAX_MEDIA_CHUNKS = 100;
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif");
    private static final Logger log = LoggerFactory.getLogger(WeComBotClient.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final ScheduledExecutorService scheduler;
    private final boolean enabled;
    private final String botId;
    private final String secret;
    private final URI endpoint;
    private final long connectTimeoutMillis;
    private final long responseTimeoutMillis;
    private final Object lifecycleMonitor = new Object();
    private final Map<String, CompletableFuture<WeComResponse>> pendingRequests = new ConcurrentHashMap<>();
    private final Map<String, WeComChat> chats = new ConcurrentHashMap<>();

    private volatile WebSocket webSocket;
    private volatile Consumer<WeComInboundMessage> messageListener;
    private volatile CompletableFuture<Void> connectionFuture;
    private volatile boolean subscribed;
    private volatile boolean stopped;
    private volatile boolean reconnectScheduled;
    private volatile int reconnectAttempts;

    public WeComBotClient(
            ObjectMapper objectMapper,
            @Value("${wecom.bot.enabled:false}") boolean enabled,
            @Value("${wecom.bot.bot-id:}") String botId,
            @Value("${wecom.bot.secret:}") String secret,
            @Value("${wecom.bot.endpoint:wss://openws.work.weixin.qq.com}") String endpoint,
            @Value("${wecom.bot.connect-timeout:5000}") long connectTimeoutMillis,
            @Value("${wecom.bot.response-timeout:10000}") long responseTimeoutMillis) {
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.botId = botId;
        this.secret = secret;
        this.endpoint = URI.create(endpoint);
        this.connectTimeoutMillis = connectTimeoutMillis;
        this.responseTimeoutMillis = responseTimeoutMillis;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMillis))
                .build();
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "wecom-bot-client");
            thread.setDaemon(true);
            return thread;
        });
    }

    @PostConstruct
    public void start() {
        if (!enabled) {
            log.info("WeCom bot client is disabled; set WECOM_BOT_ENABLED=true to enable it");
            return;
        }
        validateCredentials();
        connect();
        scheduler.scheduleWithFixedDelay(this::maintainConnection, 30, 30, TimeUnit.SECONDS);
    }

    @PreDestroy
    public void stop() {
        stopped = true;
        subscribed = false;
        scheduler.shutdownNow();
        failPendingRequests(new IllegalStateException("企微客户端已停止"));
        WebSocket socket = webSocket;
        if (socket != null && !socket.isOutputClosed()) {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "application shutdown");
        }
        webSocket = null;
    }

    public String sendMarkdown(String chatId, String chatType, String content) {
        validateEnabled();
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_MARKDOWN_BYTES) {
            throw new IllegalArgumentException("Markdown 消息不能超过 20480 个 UTF-8 字节");
        }

        ObjectNode body = objectMapper.createObjectNode();
        body.put("chatid", chatId);
        body.put("chat_type", chatTypeCode(chatType));
        body.put("msgtype", "markdown");
        body.putObject("markdown").put("content", content);
        return executeCommand("aibot_send_msg", body, "企微消息发送失败").reqId();
    }

    public void setMessageListener(Consumer<WeComInboundMessage> messageListener) {
        this.messageListener = messageListener;
    }

    public String respondMarkdown(String reqId, String content) {
        validateEnabled();
        if (reqId == null || reqId.isBlank()) {
            throw new IllegalArgumentException("回复消息的 reqId 不能为空");
        }
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_MARKDOWN_BYTES) {
            throw new IllegalArgumentException("Markdown 消息不能超过 20480 个 UTF-8 字节");
        }
        ObjectNode body = objectMapper.createObjectNode();
        body.put("msgtype", "markdown");
        body.putObject("markdown").put("content", content);
        return executeCommand("aibot_respond_msg", body, reqId, "企微消息回复失败").reqId();
    }

    public String sendImage(String chatId, String chatType, String mediaId) {
        validateEnabled();
        ObjectNode body = objectMapper.createObjectNode();
        body.put("chatid", chatId);
        body.put("chat_type", chatTypeCode(chatType));
        body.put("msgtype", "image");
        body.putObject("image").put("media_id", mediaId);
        return executeCommand("aibot_send_msg", body, "企微图片发送失败").reqId();
    }

    public WeComMedia uploadImage(String imagePath) {
        validateEnabled();
        Path path = Path.of(imagePath).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("图片文件不存在或不是普通文件：" + path);
        }
        String filename = path.getFileName().toString();
        validateImageFilename(filename);

        byte[] image;
        try {
            long size = Files.size(path);
            if (size < 5 || size > MAX_IMAGE_BYTES) {
                throw new IllegalArgumentException("图片大小必须为 5 字节至 10 MiB");
            }
            image = Files.readAllBytes(path);
        } catch (IOException e) {
            throw new IllegalStateException("读取图片失败：" + e.getMessage(), e);
        }

        int totalChunks = (image.length + MEDIA_CHUNK_BYTES - 1) / MEDIA_CHUNK_BYTES;
        if (totalChunks > MAX_MEDIA_CHUNKS) {
            throw new IllegalArgumentException("图片分片数量不能超过 100");
        }

        ObjectNode initBody = objectMapper.createObjectNode();
        initBody.put("type", "image");
        initBody.put("filename", filename);
        initBody.put("total_size", image.length);
        initBody.put("total_chunks", totalChunks);
        initBody.put("md5", md5(image));

        WeComResponse initResponse = executeCommand(
                "aibot_upload_media_init", initBody, "企微图片上传初始化失败");
        String uploadId = initResponse.body().path("upload_id").asText();
        if (uploadId.isBlank()) {
            throw new IllegalStateException("企微图片上传初始化失败：响应缺少 upload_id");
        }

        for (int index = 0; index < totalChunks; index++) {
            int start = index * MEDIA_CHUNK_BYTES;
            int end = Math.min(start + MEDIA_CHUNK_BYTES, image.length);
            ObjectNode chunkBody = objectMapper.createObjectNode();
            chunkBody.put("upload_id", uploadId);
            chunkBody.put("chunk_index", index);
            chunkBody.put("base64_data",
                    Base64.getEncoder().encodeToString(Arrays.copyOfRange(image, start, end)));
            executeCommand("aibot_upload_media_chunk", chunkBody,
                    "企微图片分片 " + index + " 上传失败");
        }

        ObjectNode finishBody = objectMapper.createObjectNode();
        finishBody.put("upload_id", uploadId);
        JsonNode responseBody = executeCommand(
                "aibot_upload_media_finish", finishBody, "企微图片上传完成失败").body();
        String mediaId = responseBody.path("media_id").asText();
        if (mediaId.isBlank()) {
            throw new IllegalStateException("企微图片上传完成失败：响应缺少 media_id");
        }
        return new WeComMedia(mediaId, responseBody.path("created_at").asLong());
    }

    private WeComResponse executeCommand(String command, JsonNode body, String errorPrefix) {
        return executeCommand(command, body, null, errorPrefix);
    }

    private WeComResponse executeCommand(String command, JsonNode body, String requestId, String errorPrefix) {
        try {
            return connect().thenCompose(ignored -> sendCommand(command, body, requestId)).join();
        } catch (CompletionException e) {
            Throwable cause = rootCause(e);
            String detail = cause instanceof java.util.concurrent.TimeoutException
                    ? "请求超时" : String.valueOf(cause.getMessage());
            throw new IllegalStateException(errorPrefix + "：" + detail, cause);
        }
    }

    private int chatTypeCode(String chatType) {
        return switch (chatType) {
            case "single" -> 1;
            case "group" -> 2;
            default -> throw new IllegalArgumentException("不支持的会话类型：" + chatType);
        };
    }

    private void validateImageFilename(String filename) {
        if (filename.getBytes(StandardCharsets.UTF_8).length > 256) {
            throw new IllegalArgumentException("图片文件名不能超过 256 个 UTF-8 字节");
        }
        int extensionSeparator = filename.lastIndexOf('.');
        String extension = extensionSeparator >= 0
                ? filename.substring(extensionSeparator + 1).toLowerCase(Locale.ROOT) : "";
        if (!IMAGE_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("仅支持 PNG、JPG/JPEG、GIF 图片");
        }
    }

    private String md5(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 JDK 不支持 MD5", e);
        }
    }

    public List<WeComChat> listChats() {
        List<WeComChat> result = new ArrayList<>(chats.values());
        result.sort(Comparator.comparing(WeComChat::lastSeenAt).reversed());
        return List.copyOf(result);
    }

    private CompletableFuture<Void> connect() {
        synchronized (lifecycleMonitor) {
            if (stopped) {
                return CompletableFuture.failedFuture(new IllegalStateException("企微客户端已停止"));
            }
            if (subscribed && webSocket != null && !webSocket.isOutputClosed()) {
                return CompletableFuture.completedFuture(null);
            }
            if (connectionFuture != null && !connectionFuture.isDone()) {
                return connectionFuture;
            }

            CompletableFuture<Void> future = new CompletableFuture<>();
            connectionFuture = future;
            future.orTimeout(connectTimeoutMillis + responseTimeoutMillis, TimeUnit.MILLISECONDS);
            future.whenComplete((ignored, error) -> {
                if (error != null && !stopped) {
                    subscribed = false;
                    closeCurrentSocket();
                    scheduleReconnect();
                }
            });

            try {
                httpClient.newWebSocketBuilder()
                        .connectTimeout(Duration.ofMillis(connectTimeoutMillis))
                        .buildAsync(endpoint, new WeComListener(future))
                        .whenComplete((socket, error) -> {
                            if (error != null) {
                                future.completeExceptionally(rootCause(error));
                            }
                        });
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
            return future;
        }
    }

    private CompletableFuture<WeComResponse> sendCommand(String command, JsonNode body) {
        return sendCommand(command, body, null);
    }

    private CompletableFuture<WeComResponse> sendCommand(String command, JsonNode body, String requestId) {
        WebSocket socket = webSocket;
        if (socket == null || socket.isOutputClosed()) {
            return CompletableFuture.failedFuture(new IllegalStateException("企微 WebSocket 尚未连接"));
        }

        String effectiveRequestId = requestId == null || requestId.isBlank()
                ? UUID.randomUUID().toString().replace("-", "") : requestId;
        ObjectNode frame = objectMapper.createObjectNode();
        frame.put("cmd", command);
        frame.putObject("headers").put("req_id", effectiveRequestId);
        if (body != null) {
            frame.set("body", body);
        }

        CompletableFuture<WeComResponse> responseFuture = new CompletableFuture<>();
        pendingRequests.put(effectiveRequestId, responseFuture);
        responseFuture.orTimeout(responseTimeoutMillis, TimeUnit.MILLISECONDS);
        responseFuture.whenComplete((ignored, error) -> pendingRequests.remove(effectiveRequestId));

        try {
            socket.sendText(frame.toString(), true).whenComplete((result, error) -> {
                if (error != null) {
                    responseFuture.completeExceptionally(rootCause(error));
                }
            });
        } catch (RuntimeException e) {
            responseFuture.completeExceptionally(e);
        }
        return responseFuture;
    }

    private void subscribe(WebSocket socket, CompletableFuture<Void> future) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("bot_id", botId);
        body.put("secret", secret);
        sendCommand("aibot_subscribe", body).whenComplete((response, error) -> {
            if (error != null) {
                future.completeExceptionally(rootCause(error));
                return;
            }
            subscribed = true;
            reconnectAttempts = 0;
            future.complete(null);
            log.info("WeCom bot WebSocket subscribed successfully");
        });
    }

    void handleFrame(String json) {
        try {
            JsonNode frame = objectMapper.readTree(json);
            String command = frame.path("cmd").asText();
            if ("aibot_msg_callback".equals(command) || "aibot_event_callback".equals(command)) {
                log.info("Received WeCom callback (plaintext): {}", frame.toPrettyString());
                registerChat(frame.path("body"));
                if ("aibot_msg_callback".equals(command)) {
                    WeComInboundMessage message = WeComInboundMessage.from(frame);
                    Consumer<WeComInboundMessage> listener = messageListener;
                    if (message.isProcessableText() && listener != null) {
                        listener.accept(message);
                    }
                }
                if ("aibot_event_callback".equals(command)
                        && "disconnected_event".equals(frame.path("body").path("event")
                        .path("eventtype").asText())) {
                    closeCurrentSocket();
                }
            }

            String requestId = frame.path("headers").path("req_id").asText();
            CompletableFuture<WeComResponse> responseFuture = pendingRequests.get(requestId);
            if (responseFuture == null) {
                return;
            }
            int errorCode = frame.path("errcode").asInt(-1);
            String errorMessage = frame.path("errmsg").asText();
            if (errorCode == 0) {
                responseFuture.complete(new WeComResponse(requestId, frame.path("body")));
            } else {
                responseFuture.completeExceptionally(
                        new IllegalStateException("企微返回错误 " + errorCode + "：" + errorMessage));
            }
        } catch (Exception e) {
            log.warn("Failed to process WeCom WebSocket frame: {}", e.getMessage());
        }
    }

    private void registerChat(JsonNode body) {
        String chatType = body.path("chattype").asText();
        String userId = body.path("from").path("userid").asText();
        String chatId = "group".equals(chatType) ? body.path("chatid").asText() : userId;
        if (chatId.isBlank() || !("single".equals(chatType) || "group".equals(chatType))) {
            return;
        }
        chats.put(chatType + ":" + chatId,
                new WeComChat(chatId, chatType, userId, Instant.now()));
        log.info("Discovered WeCom {} chat: {}", chatType, chatId);
    }

    private void maintainConnection() {
        try {
            if (stopped || !enabled) {
                return;
            }
            if (!subscribed) {
                connect();
                return;
            }
            sendCommand("ping", null).exceptionally(error -> {
                log.warn("WeCom heartbeat failed: {}", rootCause(error).getMessage());
                closeCurrentSocket();
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("WeCom connection maintenance failed: {}", e.getMessage());
            scheduleReconnect();
        }
    }

    private void handleDisconnect(WebSocket socket, Throwable error) {
        synchronized (lifecycleMonitor) {
            if (socket != null && webSocket != socket) {
                return;
            }
            webSocket = null;
            subscribed = false;
        }
        if (!stopped) {
            if (error != null) {
                log.warn("WeCom WebSocket disconnected: {}", rootCause(error).getMessage());
            } else {
                log.warn("WeCom WebSocket closed");
            }
            failPendingRequests(new IllegalStateException("企微 WebSocket 已断开"));
            CompletableFuture<Void> future = connectionFuture;
            if (future != null && !future.isDone()) {
                future.completeExceptionally(new IllegalStateException("企微 WebSocket 连接中断"));
            } else {
                scheduleReconnect();
            }
        }
    }

    private void scheduleReconnect() {
        synchronized (lifecycleMonitor) {
            if (stopped || !enabled || reconnectScheduled) {
                return;
            }
            reconnectScheduled = true;
            long delaySeconds = Math.min(30L, 1L << Math.min(reconnectAttempts, 5));
            reconnectAttempts++;
            scheduler.schedule(() -> {
                reconnectScheduled = false;
                if (!stopped && !subscribed) {
                    connect();
                }
            }, delaySeconds, TimeUnit.SECONDS);
        }
    }

    private void closeCurrentSocket() {
        WebSocket socket = webSocket;
        if (socket != null && !socket.isOutputClosed()) {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "reconnect");
        }
    }

    private void failPendingRequests(RuntimeException error) {
        pendingRequests.values().forEach(future -> future.completeExceptionally(error));
        pendingRequests.clear();
    }

    private void validateEnabled() {
        if (!enabled) {
            throw new IllegalStateException("企微机器人未启用，请设置 WECOM_BOT_ENABLED=true");
        }
        validateCredentials();
    }

    private void validateCredentials() {
        if (botId == null || botId.isBlank() || secret == null || secret.isBlank()) {
            throw new IllegalStateException("请配置 WECOM_BOT_ID 和 WECOM_BOT_SECRET");
        }
    }

    private static Throwable rootCause(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException || current instanceof java.util.concurrent.ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private record WeComResponse(String reqId, JsonNode body) {
    }

    private class WeComListener implements WebSocket.Listener {
        private final CompletableFuture<Void> future;
        private final StringBuilder incomingText = new StringBuilder();

        private WeComListener(CompletableFuture<Void> future) {
            this.future = future;
        }

        @Override
        public void onOpen(WebSocket socket) {
            webSocket = socket;
            socket.request(1);
            try {
                subscribe(socket, future);
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
        }

        @Override
        public CompletionStage<Void> onText(WebSocket socket, CharSequence data, boolean last) {
            incomingText.append(data);
            socket.request(1);
            if (last) {
                String json = incomingText.toString();
                incomingText.setLength(0);
                handleFrame(json);
            }
            return null;
        }

        @Override
        public CompletionStage<Void> onClose(WebSocket socket, int statusCode, String reason) {
            handleDisconnect(socket, null);
            return null;
        }

        @Override
        public void onError(WebSocket socket, Throwable error) {
            handleDisconnect(socket, error);
        }
    }
}
