package agent.as.wecom;

import agent.common.tool.wecom.WeComBotClient;
import agent.common.tool.wecom.WeComInboundMessage;
import agent.common.tool.wecom.WeComMessageStore;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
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
    private final boolean enabled;
    private final Duration responseTimeout;
    private final ExecutorService executor;
    private final Map<String, CompletableFuture<Void>> conversationChains = new ConcurrentHashMap<>();

    public WeComAutoReplyService(
            WeComBotClient client,
            WeComMessageStore messageStore,
            @Qualifier("xiaolanImAgent") HarnessAgent agent,
            @Value("${wecom.bot.auto-reply-enabled:true}") boolean enabled,
            @Value("${wecom.bot.reply-timeout-seconds:120}") long replyTimeoutSeconds) {
        this.client = client;
        this.messageStore = messageStore;
        this.agent = agent;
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
        if (!enabled || message == null || !message.isProcessableText()) {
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
        String prompt = buildPrompt(message);
        if (prompt.isBlank()) {
            respondSafely(message, "请告诉我需要处理什么问题。");
            return;
        }

        String reply;
        try {
            RuntimeContext context = RuntimeContext.builder()
                    .sessionId(message.conversationKey())
                    .userId(message.userId())
                    .build();
            Msg request = Msg.builder()
                    .name(message.userId())
                    .role(MsgRole.USER)
                    .textContent(prompt)
                    .build();
            Msg response = agent.call(request, context).block(responseTimeout);
            reply = response == null ? null : response.getTextContent();
            if (reply == null || reply.isBlank()) {
                reply = FAILURE_REPLY;
            }
        } catch (RuntimeException e) {
            log.error("WeCom agent call failed for message {}: {}", message.msgId(), e.getMessage());
            reply = FAILURE_REPLY;
        }
        respondSafely(message, reply);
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
