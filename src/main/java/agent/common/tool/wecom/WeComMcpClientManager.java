package agent.common.tool.wecom;

import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

@Component
public class WeComMcpClientManager {

    private static final Logger log = LoggerFactory.getLogger(WeComMcpClientManager.class);

    private final Map<String, McpClientWrapper> clients = new LinkedHashMap<>();

    @Autowired
    public WeComMcpClientManager(
            @Value("${wecom.mcp.message-url:}") String messageUrl,
            @Value("${wecom.mcp.message-api-key:}") String messageApiKey,
            @Value("${wecom.mcp.schedule-url:}") String scheduleUrl,
            @Value("${wecom.mcp.schedule-api-key:}") String scheduleApiKey,
            @Value("${wecom.mcp.todo-url:}") String todoUrl,
            @Value("${wecom.mcp.todo-api-key:}") String todoApiKey,
            @Value("${wecom.mcp.meeting-url:}") String meetingUrl,
            @Value("${wecom.mcp.meeting-api-key:}") String meetingApiKey,
            @Value("${wecom.mcp.timeout-ms:30000}") long timeoutMillis,
            @Value("${wecom.mcp.initialization-timeout-ms:15000}") long initializationTimeoutMillis) {
        this(List.of(
                        new ServerConfig("wecom_message", messageUrl, messageApiKey),
                        new ServerConfig("wecom_schedule", scheduleUrl, scheduleApiKey),
                        new ServerConfig("wecom_todo", todoUrl, todoApiKey),
                        new ServerConfig("wecom_meeting", meetingUrl, meetingApiKey)),
                Duration.ofMillis(timeoutMillis), Duration.ofMillis(initializationTimeoutMillis),
                WeComMcpClientManager::createClient);
    }

    WeComMcpClientManager(
            List<ServerConfig> servers,
            Duration timeout,
            Duration initializationTimeout,
            McpClientFactory clientFactory) {
        try {
            servers.forEach(server -> addClient(server, timeout, initializationTimeout, clientFactory));
        } catch (RuntimeException | Error e) {
            close();
            throw e;
        }
    }

    public void registerTools(Toolkit toolkit) {
        clients.forEach((name, client) -> {
            Set<String> before = toolkit.getToolNames();
            toolkit.registerMcpClient(client).block();
            Set<String> registered = new TreeSet<>(toolkit.getToolNames());
            registered.removeAll(before);
            log.info("Registered {} tools from WeCom MCP server '{}': {}",
                    registered.size(), name, registered);
        });
    }

    private void addClient(
            ServerConfig server,
            Duration timeout,
            Duration initializationTimeout,
            McpClientFactory clientFactory) {
        if (server.apiKey() == null || server.apiKey().isBlank()) {
            return;
        }
        if (server.url() == null || server.url().isBlank()) {
            throw new IllegalArgumentException(
                    "WeCom MCP URL must be configured when API key is set: " + server.name());
        }
        String url = server.url().trim();
        URI uri = URI.create(url);
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("WeCom MCP URL must use HTTPS: " + server.name());
        }
        clients.put(server.name(), Objects.requireNonNull(clientFactory.create(
                server.name(), url, server.apiKey().trim(), timeout, initializationTimeout)));
    }

    private static McpClientWrapper createClient(
            String name,
            String url,
            String apiKey,
            Duration timeout,
            Duration initializationTimeout) {
        return McpClientBuilder.create(name)
                .streamableHttpTransport(url)
                .queryParam("apikey", apiKey)
                .timeout(timeout)
                .initializationTimeout(initializationTimeout)
                .protocolVersions("2024-11-05", "2025-03-26", "2025-06-18")
                .buildAsync()
                .block();
    }

    @PreDestroy
    public void close() {
        clients.forEach((name, client) -> {
            try {
                client.close();
            } catch (RuntimeException e) {
                log.warn("Failed to close WeCom MCP server '{}': {}", name, e.getMessage());
            }
        });
        clients.clear();
    }

    record ServerConfig(String name, String url, String apiKey) {
    }

    @FunctionalInterface
    interface McpClientFactory {
        McpClientWrapper create(
                String name,
                String url,
                String apiKey,
                Duration timeout,
                Duration initializationTimeout);
    }
}
