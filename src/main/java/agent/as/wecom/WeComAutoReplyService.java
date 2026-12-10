package agent.as.wecom;

import agent.common.tool.wecom.WeComBotClient;
import agent.common.tool.wecom.WeComImageData;
import agent.common.tool.wecom.WeComInboundMessage;
import agent.common.tool.wecom.WeComMediaService;
import agent.common.tool.wecom.WeComMessageStore;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Base64Source;
import io.agentscope.core.message.ImageBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.harness.agent.HarnessAgent;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class WeComAutoReplyService {

    private static final Logger log = LoggerFactory.getLogger(WeComAutoReplyService.class);
    private static final String FAILURE_REPLY = "抱歉，我暂时无法处理这条消息，请稍后再试。";

    private final WeComBotClient client;
    private final WeComMessageStore messageStore;
    private final HarnessAgent agent;
    private final HarnessAgent visionAgent;
    private final WeComMediaService mediaService;
    private final String imagePrompt;
    private final boolean enabled;
    private final Duration responseTimeout;
    private final ExecutorService executor;
    private final Map<String, CompletableFuture<Void>> conversationChains = new ConcurrentHashMap<>();

    public WeComAutoReplyService(
            WeComBotClient client,
            WeComMessageStore messageStore,
            @Qualifier("xiaolanImAgent") HarnessAgent agent,
            @Qualifier("xiaolanImVisionAgent") HarnessAgent visionAgent,
            WeComMediaService mediaService,
            @Value("${wecom.bot.auto-reply-enabled:true}") boolean enabled,
            @Value("${wecom.bot.reply-timeout-seconds:120}") long replyTimeoutSeconds,
            @Value("${wecom.bot.image-prompt:请描述这张图片的主要内容，并提取其中的关键文字或数据。}") String imagePrompt) {
        this.client = client;
        this.messageStore = messageStore;
        this.agent = agent;
        this.visionAgent = visionAgent;
        this.mediaService = mediaService;
        this.imagePrompt = imagePrompt;
        this.enabled = enabled;
        this.responseTimeout = Duration.ofSeconds(replyTimeoutSeconds);
        AtomicInteger threadNumber = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable,
                    "wecom-auto-reply-" + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    @PostConstruct
    public void start() {
        if (enabled) {
            client.setMessageListener(this::dispatch);
            log.info("WeCom auto reply is enabled");
        }
    }

    @PreDestroy
    public void stop() {
        client.setMessageListener(null);
        executor.shutdownNow();
    }

    public void dispatch(WeComInboundMessage message) {
        if (!enabled || message == null || !message.isProcessable()) {
            return;
        }
        try {
            if (!messageStore.saveIfAbsent(message)) {
                log.info("Ignore duplicate WeCom message: {}", message.msgId());
                return;
            }
        } catch (RuntimeException e) {
            log.error("Cannot persist WeCom message {}: {}", message.msgId(), e.getMessage());
            return;
        }

        String conversationKey = message.conversationKey();
        CompletableFuture<Void> next = conversationChains.compute(conversationKey, (key, previous) -> {
            CompletableFuture<Void> previousHandled = previous == null
                    ? CompletableFuture.completedFuture(null) : previous.exceptionally(error -> null);
            return previousHandled.thenRunAsync(() -> process(message), executor);
        });
        next.whenComplete((ignored, error) -> conversationChains.remove(conversationKey, next));
    }

    private void process(WeComInboundMessage message) {
        if (message.isProcessableImage()) {
            processImage(message);
        } else {
            processText(message);
        }
    }

    private void processText(WeComInboundMessage message) {
        String prompt = buildPrompt(message);
        if (prompt.isBlank()) {
            respondSafely(message, "请告诉我需要处理什么问题。");
            return;
        }

        String reply;
        try {
            Msg request = Msg.builder()
                    .name(message.userId())
                    .role(MsgRole.USER)
                    .textContent(prompt)
                    .build();
            Msg response = agent.call(request, runtimeContext(message)).block(responseTimeout);
            reply = responseText(response);
        } catch (RuntimeException e) {
            log.error("WeCom agent call failed for message {}: {}", message.msgId(), e.getMessage());
            reply = FAILURE_REPLY;
        }
        respondSafely(message, reply);
    }

    private void processImage(WeComInboundMessage message) {
        String reply;
        try {
            WeComImageData image = mediaService.downloadAndDecryptImage(message.rawBody());
            String prompt = "group".equals(message.chatType())
                    ? "[企微用户 " + message.userId() + "] " + imagePrompt : imagePrompt;
            TextBlock text = TextBlock.builder().text(prompt).build();
            ImageBlock imageBlock = ImageBlock.builder()
                    .source(Base64Source.builder()
                            .mediaType(image.mediaType())
                            .data(image.base64Content())
                            .build())
                    .build();
            Msg request = Msg.builder()
                    .name(message.userId())
                    .role(MsgRole.USER)
                    .content(text, imageBlock)
                    .build();
            Msg response = visionAgent.call(request, runtimeContext(message)).block(responseTimeout);
            reply = responseText(response);
        } catch (RuntimeException e) {
            log.error("WeCom vision call failed for message {}: {}", message.msgId(), e.getMessage());
            reply = FAILURE_REPLY;
        }
        respondSafely(message, reply);
    }

    private RuntimeContext runtimeContext(WeComInboundMessage message) {
        return RuntimeContext.builder()
                .sessionId(message.conversationKey())
                .userId(message.userId())
                .build();
    }

    private String responseText(Msg response) {
        String reply = response == null ? null : response.getTextContent();
        return reply == null || reply.isBlank() ? FAILURE_REPLY : reply;
    }

    private String buildPrompt(WeComInboundMessage message) {
        String content = message.content().trim();
        if ("group".equals(message.chatType())) {
            content = content.replaceFirst("^@[^\\s]+\\s*", "").trim();
            return "[企微用户 " + message.userId() + "] " + content;
        }
        return content;
    }

    private void respondSafely(WeComInboundMessage message, String content) {
        try {
            client.respondMarkdown(message.reqId(), content);
        } catch (RuntimeException e) {
            log.error("WeCom reply failed for message {}: {}", message.msgId(), e.getMessage());
        }
    }
}
