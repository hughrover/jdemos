package agent.as.wecom;

import agent.common.tool.wecom.WeComBotClient;
import agent.common.tool.wecom.WeComImageData;
import agent.common.tool.wecom.WeComInboundMessage;
import agent.common.tool.wecom.WeComMediaService;
import agent.common.tool.wecom.WeComMessageStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Base64Source;
import io.agentscope.core.message.ImageBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.harness.agent.HarnessAgent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeComAutoReplyServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private WeComBotClient client;
    private WeComMessageStore messageStore;
    private HarnessAgent agent;
    private HarnessAgent visionAgent;
    private WeComMediaService mediaService;
    private WeComAutoReplyService service;

    @BeforeEach
    void setUp() {
        client = mock(WeComBotClient.class);
        messageStore = mock(WeComMessageStore.class);
        agent = mock(HarnessAgent.class);
        visionAgent = mock(HarnessAgent.class);
        mediaService = mock(WeComMediaService.class);
        when(messageStore.saveIfAbsent(any())).thenReturn(true);
        when(agent.call(any(Msg.class), any(RuntimeContext.class))).thenReturn(
                Mono.just(Msg.builder().role(MsgRole.ASSISTANT).textContent("智能体回答").build()));
        when(visionAgent.call(any(Msg.class), any(RuntimeContext.class))).thenReturn(
                Mono.just(Msg.builder().role(MsgRole.ASSISTANT).textContent("图片分析回答").build()));
        service = new WeComAutoReplyService(client, messageStore, agent, visionAgent, mediaService,
                true, 5, "分析这张图片");
        service.start();
    }

    @AfterEach
    void tearDown() {
        service.stop();
    }

    @Test
    void repliesToSingleChatWithDedicatedSession() {
        service.dispatch(message("single", "single-user", "single-user", "你好"));

        verify(client, timeout(2_000)).respondMarkdown("req-msg-1", "智能体回答");
        ArgumentCaptor<Msg> requestCaptor = ArgumentCaptor.forClass(Msg.class);
        ArgumentCaptor<RuntimeContext> contextCaptor = ArgumentCaptor.forClass(RuntimeContext.class);
        verify(agent).call(requestCaptor.capture(), contextCaptor.capture());
        assertEquals("你好", requestCaptor.getValue().getTextContent());
        assertEquals("wecom:single:single-user", contextCaptor.getValue().getSessionId());
        assertEquals("single-user", contextCaptor.getValue().getUserId());
    }

    @Test
    void stripsMentionAndRepliesToGroupChat() {
        service.dispatch(message("group", "group-chat", "group-user", "@小蓝 介绍一下项目"));

        verify(client, timeout(2_000)).respondMarkdown("req-msg-1", "智能体回答");
        ArgumentCaptor<Msg> requestCaptor = ArgumentCaptor.forClass(Msg.class);
        ArgumentCaptor<RuntimeContext> contextCaptor = ArgumentCaptor.forClass(RuntimeContext.class);
        verify(agent).call(requestCaptor.capture(), contextCaptor.capture());
        assertEquals("[企微用户 group-user] 介绍一下项目", requestCaptor.getValue().getTextContent());
        assertEquals("wecom:group:group-chat", contextCaptor.getValue().getSessionId());
    }

    @Test
    void ignoresDuplicateMessageBeforeCallingAgent() {
        when(messageStore.saveIfAbsent(any())).thenReturn(true, false);
        WeComInboundMessage message = message("single", "single-user", "single-user", "只回答一次");

        service.dispatch(message);
        service.dispatch(message);

        verify(client, timeout(2_000)).respondMarkdown("req-msg-1", "智能体回答");
        verify(agent, times(1)).call(any(Msg.class), any(RuntimeContext.class));
    }

    @Test
    void downloadsDecryptsAndSendsImageToVisionAgent() {
        when(mediaService.downloadAndDecryptImage(any())).thenReturn(
                new WeComImageData(new byte[]{1, 2, 3}, "image/png"));
        var rawBody = objectMapper.createObjectNode();
        rawBody.putObject("image").put("url", "https://example.test/image").put("aeskey", "key");
        WeComInboundMessage message = new WeComInboundMessage(
                "image-msg", "req-image", "single-user", "single", "single-user", "image", "[图片]",
                rawBody, Instant.now());

        service.dispatch(message);

        verify(client, timeout(2_000)).respondMarkdown("req-image", "图片分析回答");
        ArgumentCaptor<Msg> requestCaptor = ArgumentCaptor.forClass(Msg.class);
        verify(visionAgent).call(requestCaptor.capture(), any(RuntimeContext.class));
        Msg request = requestCaptor.getValue();
        assertEquals("分析这张图片", request.getTextContent());
        assertEquals(1, request.getContentBlocks(ImageBlock.class).size());
        Base64Source source = (Base64Source) request.getContentBlocks(ImageBlock.class)
                .get(0).getSource();
        assertEquals("image/png", source.getMediaType());
        assertEquals("AQID", source.getData());
        verify(agent, times(0)).call(any(Msg.class), any(RuntimeContext.class));
    }

    @Test
    void repliesWithFailureMessageWhenAgentFails() {
        when(agent.call(any(Msg.class), any(RuntimeContext.class)))
                .thenReturn(Mono.error(new IllegalStateException("model unavailable")));

        service.dispatch(message("single", "single-user", "single-user", "你好"));

        verify(client, timeout(2_000)).respondMarkdown(
                "req-msg-1", "抱歉，我暂时无法处理这条消息，请稍后再试。");
    }

    private WeComInboundMessage message(String chatType, String chatId, String userId, String content) {
        return new WeComInboundMessage(
                "msg-1", "req-msg-1", chatId, chatType, userId, "text", content,
                objectMapper.createObjectNode().put("test", true), Instant.now());
    }
}
