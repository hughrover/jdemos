package agent.common.tool.wecom;

import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WeComMcpClientManagerTest {

    @Test
    void registersFourClientsWithIndependentApiKeys() {
        Map<String, McpClientWrapper> wrappers = new LinkedHashMap<>();
        List<String> created = new ArrayList<>();
        Toolkit toolkit = mock(Toolkit.class);
        when(toolkit.registerMcpClient(any())).thenReturn(Mono.empty());
        when(toolkit.getToolNames()).thenReturn(Set.of());

        WeComMcpClientManager manager = new WeComMcpClientManager(
                List.of(
                        server("wecom_message", "msg", "message-key"),
                        server("wecom_schedule", "schedule", "schedule-key"),
                        server("wecom_todo", "todo", "todo-key"),
                        server("wecom_meeting", "meeting", "meeting-key")),
                Duration.ofSeconds(30), Duration.ofSeconds(15),
                (name, url, apiKey, timeout, initializationTimeout) -> {
                    created.add(name + ":" + url + ":" + apiKey + ":"
                            + timeout.toSeconds() + ":" + initializationTimeout.toSeconds());
                    return wrappers.computeIfAbsent(name, key -> mock(McpClientWrapper.class));
                });

        manager.registerTools(toolkit);

        assertEquals(4, created.size());
        assertEquals("wecom_message:https://qyapi.weixin.qq.com/mcp/v2/bot/msg?apikey=:message-key:30:15",
                created.get(0));
        assertEquals("wecom_schedule:https://qyapi.weixin.qq.com/mcp/v2/bot/schedule?apikey=:schedule-key:30:15",
                created.get(1));
        assertEquals("wecom_todo:https://qyapi.weixin.qq.com/mcp/v2/bot/todo?apikey=:todo-key:30:15",
                created.get(2));
        assertEquals("wecom_meeting:https://qyapi.weixin.qq.com/mcp/v2/bot/meeting?apikey=:meeting-key:30:15",
                created.get(3));
        wrappers.values().forEach(wrapper -> verify(toolkit).registerMcpClient(wrapper));

        manager.close();
        wrappers.values().forEach(wrapper -> verify(wrapper).close());
    }

    @Test
    void disablesServersWithoutApiKeys() {
        AtomicInteger creations = new AtomicInteger();
        Toolkit toolkit = mock(Toolkit.class);
        WeComMcpClientManager manager = new WeComMcpClientManager(
                List.of(
                        new WeComMcpClientManager.ServerConfig("wecom_message",
                                "https://qyapi.weixin.qq.com/mcp/v2/bot/msg?apikey=", ""),
                        new WeComMcpClientManager.ServerConfig("wecom_schedule", "", " ")),
                Duration.ofSeconds(30), Duration.ofSeconds(15),
                (name, url, apiKey, timeout, initializationTimeout) -> {
                    creations.incrementAndGet();
                    return mock(McpClientWrapper.class);
                });

        manager.registerTools(toolkit);

        assertEquals(0, creations.get());
        verifyNoInteractions(toolkit);
        manager.close();
    }

    @Test
    void requiresUrlWhenApiKeyIsConfigured() {
        assertThrows(IllegalArgumentException.class, () -> new WeComMcpClientManager(
                List.of(new WeComMcpClientManager.ServerConfig("wecom_message", "", "message-key")),
                Duration.ofSeconds(30), Duration.ofSeconds(15),
                (name, url, apiKey, timeout, initializationTimeout) -> mock(McpClientWrapper.class)));
    }

    @Test
    void rejectsNonHttpsUrls() {
        assertThrows(IllegalArgumentException.class, () -> new WeComMcpClientManager(
                List.of(new WeComMcpClientManager.ServerConfig("wecom_message",
                        "http://qyapi.weixin.qq.com/mcp/v2/bot/msg?apikey=", "message-key")),
                Duration.ofSeconds(30), Duration.ofSeconds(15),
                (name, url, apiKey, timeout, initializationTimeout) -> mock(McpClientWrapper.class)));
    }

    @Test
    void createsClientWithCompatibleMcpRuntime() {
        McpClientWrapper client = McpClientBuilder.create("wecom_message")
                .streamableHttpTransport("https://qyapi.weixin.qq.com/mcp/v2/bot/msg")
                .queryParam("apikey", "test-key")
                .buildAsync()
                .block();
        try {
            assertNotNull(client);
        } finally {
            if (client != null) {
                client.close();
            }
        }
    }

    private WeComMcpClientManager.ServerConfig server(String name, String path, String apiKey) {
        return new WeComMcpClientManager.ServerConfig(name,
                "https://qyapi.weixin.qq.com/mcp/v2/bot/" + path + "?apikey=", apiKey);
    }
}
