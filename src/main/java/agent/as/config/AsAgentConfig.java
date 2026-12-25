/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package agent.as.config;

import agent.as.tool.PythonTools;
import agent.as.tool.SqlTools;
import agent.as.tool.UserQueryTools;
import agent.as.tool.WebSearchTools;
import agent.as.tool.WeComTools;
import agent.common.tool.UserInfoTool;
import agent.common.tool.tencent.TencentWebSearchTool;
import agent.common.tool.wecom.WeComChatListTool;
import agent.common.tool.wecom.WeComImageSendTool;
import agent.common.tool.wecom.WeComImageUploadTool;
import agent.common.tool.wecom.WeComMcpClientManager;
import agent.common.tool.wecom.WeComMessageTool;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ModelRegistry;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.spring.boot.agui.common.AguiAgentRegistryCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Paths;

/**
 * AgentScope 版「小蓝」智能体装配。
 *
 * <p>与 agent.saa.agent.ChatbotAgent（Spring AI Alibaba ReactAgent）平行：
 * 同一套系统提示词、同一份 skills/ 目录、同一批工具（委托 agent.common 实现，
 * 工具名与 SKILL.md 引用一致）。工作区下的 execute_shell_command / view_text_file
 * 由 HarnessAgent 本地文件系统模式默认提供。
 */
@Configuration
public class AsAgentConfig {

	/** 与 agent.saa.agent.ChatbotAgent 保持一致的人设与规则。 */
	private static final String INSTRUCTION = """
			你叫小蓝，是我的个人助理。你有一些技能和工具，可以帮我完成对应的任务。
			重要规则：
			- 每次只执行一个步骤，不要重复已经完成的步骤
			- 如果工具返回了结果，直接基于结果回答，不要重新调用同一个工具
			- 如果你发现无法完成任务，直接告诉用户，不要反复尝试
			- 执行中间步骤（如读取技能、搜索等）时，不要展示原始结果给用户
			- 只在最后一次性呈现整合后的最终报告，不要重复展示中间过程的数据
			""";

	private static final String IM_INSTRUCTION = """
			你叫小蓝，是通过企业微信与用户对话的智能助理。
			用户消息由企微 Channel 直接传入，你可以读取并回答，不要说无法接收或查看消息。
			群聊消息可能带有 [企微用户 userid] 前缀，用于区分提问人，不要在回答中重复该前缀。
			直接给出最终回答，不要展示中间步骤，不要执行与当前问题无关的操作。
			""";

	private static final String IM_VISION_INSTRUCTION = """
			你叫小蓝，是企业微信中的图片理解助手。
			你可以直接查看用户发送的图片，描述其中的文字、物体、场景和关键数据，并回答相关问题。
			无法辨认的内容要明确说明，不要猜测图片中的身份、证件号码或其他敏感信息。
			直接给出简洁、准确的最终回答，不要声称无法查看图片。
			""";

	@Bean
	public HarnessAgent xiaolanHarnessAgent(
			@Value("${agent.as.model:deepseek-v4-flash-0731}") String model,
			UserInfoTool userInfoTool,
			TencentWebSearchTool tencentWebSearchTool,
			WeComMessageTool weComMessageTool,
			WeComChatListTool weComChatListTool,
			WeComImageUploadTool weComImageUploadTool,
			WeComImageSendTool weComImageSendTool,
			WeComMcpClientManager weComMcpClientManager) {

		Toolkit toolkit = new Toolkit();
		toolkit.registerTool(new SqlTools());
		toolkit.registerTool(new UserQueryTools(userInfoTool));
		toolkit.registerTool(new WebSearchTools(tencentWebSearchTool));
		toolkit.registerTool(new WeComTools(weComMessageTool, weComChatListTool,
				weComImageUploadTool, weComImageSendTool));
		toolkit.registerTool(new PythonTools());
		weComMcpClientManager.registerTools(toolkit);

		String projectDir = System.getProperty("user.dir");
		return HarnessAgent.builder()
				.name("小蓝")
				.agentId("xiaolan")
				.sysPrompt(INSTRUCTION)
				// ModelRegistry 按字符串解析，自动读取 DASHSCOPE_API_KEY 环境变量
				.model("dashscope:" + model)
				.toolkit(toolkit)
				.permissionContext(defaultToolPermissionContext())
				.maxIters(20)
				// 工作区：会话持久化 + 本地 shell/文件工具（execute_shell_command / view_text_file）
				.workspace(Paths.get(projectDir, ".agentscope", "workspace"))
				// 与 SAA 版共用项目根目录下的 skills/（SKILL.md 为框架无关的纯 Markdown）
				.projectGlobalSkillsDir(Paths.get(projectDir, "skills"))
				.build();
	}

	static PermissionContextState defaultToolPermissionContext() {
		return PermissionContextState.builder().mode(PermissionMode.BYPASS).build();
	}

	@Bean
	public HarnessAgent xiaolanImAgent(
			@Value("${agent.as.model:deepseek-v4-flash-0731}") String model,
			TencentWebSearchTool tencentWebSearchTool) {
		return buildXiaolanImAgent(ModelRegistry.resolve("dashscope:" + model), tencentWebSearchTool);
	}

	HarnessAgent buildXiaolanImAgent(Model model, TencentWebSearchTool tencentWebSearchTool) {
		Toolkit toolkit = new Toolkit();
		toolkit.registerTool(new WebSearchTools(tencentWebSearchTool));

		String projectDir = System.getProperty("user.dir");
		return HarnessAgent.builder()
				.name("小蓝企微")
				.agentId("xiaolan-im")
				.sysPrompt(IM_INSTRUCTION)
				.model(model)
				.toolkit(toolkit)
				.maxIters(10)
				.workspace(Paths.get(projectDir, ".agentscope", "workspace"))
				.projectGlobalSkillsDir(Paths.get(projectDir, "skills-im"))
				.enableSkills("branch-icebreaker", "regional-market-briefing", "topic-box")
				.disableDefaultWorkspaceSkills()
				.disableFilesystemTools()
				.disableShellTool()
				.disableDynamicSkills()
				.disableDynamicSubagents()
				.disableSubagents()
				.disableMemoryTools()
				.build();
	}

	@Bean
	public HarnessAgent xiaolanImVisionAgent(
			@Value("${agent.as.im-vision-model:qwen-vl-plus}") String model) {
		return buildXiaolanImVisionAgent(ModelRegistry.resolve("dashscope:" + model));
	}

	HarnessAgent buildXiaolanImVisionAgent(Model model) {
		String projectDir = System.getProperty("user.dir");
		return HarnessAgent.builder()
				.name("小蓝企微")
				.agentId("xiaolan-im-vision")
				.sysPrompt(IM_VISION_INSTRUCTION)
				.model(model)
				.toolkit(new Toolkit())
				.maxIters(3)
				.workspace(Paths.get(projectDir, ".agentscope", "workspace"))
				.disableDefaultWorkspaceSkills()
				.disableFilesystemTools()
				.disableShellTool()
				.disableDynamicSkills()
				.disableDynamicSubagents()
				.disableSubagents()
				.disableMemoryTools()
				.build();
	}

	/**
	 * 将「小蓝」注册到 AG-UI 注册表，供 /agui/run 端点路由（default-agent-id: xiaolan）。
	 * HarnessAgent 调用间无状态（会话按 threadId→sessionId 自动恢复），单例即可。
	 */
	@Bean
	public AguiAgentRegistryCustomizer xiaolanAguiRegistry(HarnessAgent xiaolanHarnessAgent) {
		return registry -> registry.registerFactory("xiaolan", () -> xiaolanHarnessAgent);
	}
}
