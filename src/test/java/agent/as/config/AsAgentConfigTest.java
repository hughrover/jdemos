package agent.as.config;

import agent.common.tool.tencent.TencentWebSearchTool;
import io.agentscope.core.model.Model;
import io.agentscope.harness.agent.HarnessAgent;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class AsAgentConfigTest {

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
