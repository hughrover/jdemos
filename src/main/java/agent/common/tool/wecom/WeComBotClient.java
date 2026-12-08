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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Component
public class WeComBotClient {

    public static final int MAX_MARKDOWN_BYTES = 20_480;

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
        if (!enabled) {
            throw new IllegalStateException("企微机器人未启用，请设置 WECOM_BOT_ENABLED=true");
        }
        validateCredentials();
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_MARKDOWN_BYTES) {
            throw new IllegalArgumentException("Markdown 消息不能超过 20480 个 UTF-8 字节");
        }

        int chatTypeCode = switch (chatType) {
            case "single" -> 1;
            case "group" -> 2;
            default -> throw new IllegalArgumentException("不支持的会话类型：" + chatType);
        };

        ObjectNode body = objectMapper.createObjectNode();
        body.put("chatid", chatId);
        body.put("chat_type", chatTypeCode);
        body.put("msgtype", "markdown");
        body.putObject("markdown").put("content", content);

        try {
            WeComResponse response = connect()
                    .thenCompose(ignored -> sendCommand("aibot_send_msg", body))
                    .join();
            return response.reqId();
        } catch (CompletionException e) {
            Throwable cause = rootCause(e);
            throw new IllegalStateException("企微消息发送失败：" + cause.getMessage(), cause);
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
        WebSocket socket = webSocket;
        if (socket == null || socket.isOutputClosed()) {
            return CompletableFuture.failedFuture(new IllegalStateException("企微 WebSocket 尚未连接"));
        }

        String requestId = UUID.randomUUID().toString().replace("-", "");
        ObjectNode frame = objectMapper.createObjectNode();
        frame.put("cmd", command);
        frame.putObject("headers").put("req_id", requestId);
        if (body != null) {
            frame.set("body", body);
        }

        CompletableFuture<WeComResponse> responseFuture = new CompletableFuture<>();
        pendingRequests.put(requestId, responseFuture);
        responseFuture.orTimeout(responseTimeoutMillis, TimeUnit.MILLISECONDS);
        responseFuture.whenComplete((ignored, error) -> pendingRequests.remove(requestId));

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
                registerChat(frame.path("body"));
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
                responseFuture.complete(new WeComResponse(requestId));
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

    private record WeComResponse(String reqId) {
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
