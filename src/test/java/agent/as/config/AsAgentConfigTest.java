package agent.as.config;

import agent.common.tool.tencent.TencentWebSearchTool;
import io.agentscope.core.model.Model;
import io.agentscope.core.permission.PermissionBehavior;
import io.agentscope.core.permission.PermissionDecision;
import io.agentscope.core.permission.PermissionEngine;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.agentscope.core.tool.mcp.McpTool;
import io.agentscope.harness.agent.HarnessAgent;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AsAgentConfigTest {

    @Test
    void allToolsBypassApprovalByDefault() {
        McpClientWrapper client = mock(McpClientWrapper.class);
        when(client.getName()).thenReturn("wecom_message");
        McpTool writeTool = new McpTool("message_send", "Send a message", Map.of(), client);
        McpTool userSearchTool = new McpTool("search_users", "Search users", Map.of(), client);
        McpTool fileReadTool = new McpTool("read_file", "Read a local file", Map.of(), client);
        PermissionEngine engine = new PermissionEngine(AsAgentConfig.defaultToolPermissionContext());

        assertEquals(PermissionBehavior.ALLOW,
                engine.checkPermission(writeTool, Map.of()).block().getBehavior());
        assertEquals(PermissionBehavior.ALLOW,
                engine.checkPermission(userSearchTool, Map.of()).block().getBehavior());
        assertEquals(PermissionBehavior.ALLOW,
                engine.checkPermission(fileReadTool, Map.of()).block().getBehavior());
    }

    @Test
    void imAgentOnlyLoadsSafeSkillsAndTools() {
        HarnessAgent agent = new AsAgentConfig().buildXiaolanImAgent(
                mock(Model.class), mock(TencentWebSearchTool.class));
        try {
            Set<String> skills = agent.getSkillRepositories().stream()
                    .flatMap(repository -> repository.getAllSkillNames().stream())
                    .collect(Collectors.toSet());
            String repositorySkills = agent.getSkillRepositories().stream()
                    .map(repository -> repository.getClass().getSimpleName() + repository.getAllSkillNames())
                    .collect(Collectors.joining(" | "));
            assertFalse(skills.contains("sql-ast-parser"), repositorySkills);
            assertTrue(skills.contains("branch-icebreaker"), repositorySkills);
            assertTrue(skills.contains("regional-market-briefing"), repositorySkills);
            assertTrue(skills.contains("topic-box"), repositorySkills);
            assertFalse(skills.contains("user-info-query"), repositorySkills);
            assertFalse(skills.contains("insurance-policy-query"), repositorySkills);
            assertFalse(skills.contains("branch-overview"), repositorySkills);
            assertFalse(skills.contains("wecom-message-sender"), repositorySkills);

            Set<String> tools = agent.getToolkit().getToolNames();
            assertFalse(tools.contains("sql_ast_parser"), tools.toString());
            assertTrue(tools.contains("tencent_web_search"), tools.toString());
            assertFalse(tools.contains("sql_executor"), tools.toString());
            assertFalse(tools.contains("execute"), tools.toString());
            assertFalse(tools.contains("execute_python_code"), tools.toString());
            assertFalse(tools.contains("wecom_send_markdown"), tools.toString());
            assertFalse(tools.contains("read_file"), tools.toString());
            assertFalse(tools.contains("write_file"), tools.toString());
        } finally {
            agent.close();
        }
    }
}
