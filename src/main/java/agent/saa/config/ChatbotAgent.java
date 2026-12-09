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
package agent.saa.config;

import agent.saa.debug.ResponseDebugInterceptor;
import agent.saa.dedup.ResponseDeduplicationInterceptor;
import agent.common.tool.python.PythonTool;
import agent.common.tool.UserInfoTool;
import agent.common.tool.tencent.TencentWebSearchTool;
import agent.common.tool.wecom.WeComChatListTool;
import agent.common.tool.wecom.WeComImageSendTool;
import agent.common.tool.wecom.WeComImageUploadTool;
import agent.common.tool.wecom.WeComMessageTool;
import agent.common.tool.sql.SqlAstTool;
import agent.common.tool.sql.SqlExecutorTool;
import agent.common.tool.nl.NlToSqlTool;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.hook.shelltool.ShellToolAgentHook;
import com.alibaba.cloud.ai.graph.agent.hook.skills.SkillsAgentHook;
import com.alibaba.cloud.ai.graph.agent.tools.ShellTool;
import com.alibaba.cloud.ai.graph.agent.extension.tools.filesystem.ReadFileTool;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.alibaba.cloud.ai.graph.skills.registry.SkillRegistry;
import com.alibaba.cloud.ai.graph.skills.registry.filesystem.FileSystemSkillRegistry;

import org.springframework.ai.chat.model.ChatModel;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;


@Configuration
public class ChatbotAgent {

	private static final String INSTRUCTION = """
			你叫小蓝，是我的个人助理。你有一些技能和工具，可以帮我完成对应的任务。
			重要规则：
			- 每次只执行一个步骤，不要重复已经完成的步骤
			- 如果工具返回了结果，直接基于结果回答，不要重新调用同一个工具
			- 如果你发现无法完成任务，直接告诉用户，不要反复尝试
			- 执行中间步骤（如读取技能、搜索等）时，不要展示原始结果给用户
			- 只在最后一次性呈现整合后的最终报告，不要重复展示中间过程的数据
			""";

	@Bean
	public ReactAgent chatbotReactAgent(ChatModel chatModel,
			ToolCallback executeShellCommand,
			ToolCallback executePythonCode,
			ToolCallback viewTextFile,
			ToolCallback searchUsers,
			ToolCallback tencentWebSearch,
			ToolCallback wecomSendMarkdown,
			ToolCallback wecomListChats,
			ToolCallback wecomUploadImage,
			ToolCallback wecomSendImage,
			ToolCallback sqlAstParser,
			ToolCallback nlToSqlConverter,
			ToolCallback sqlExecutor,
			SkillRegistry skillRegistry,
			MemorySaver memorySaver) {

		SkillsAgentHook skillsHook = SkillsAgentHook.builder()
				.skillRegistry(skillRegistry)
				.build();

		ShellToolAgentHook shellHook = ShellToolAgentHook.builder()
				.shellToolName(executeShellCommand.getToolDefinition().name())
				.build();

		return ReactAgent.builder()
				.name("小蓝")
				.model(chatModel)
				.instruction(INSTRUCTION)
				.enableLogging(true)
				.saver(memorySaver)
				.hooks(List.of(skillsHook, shellHook))
				.interceptors(new ResponseDebugInterceptor(), new ResponseDeduplicationInterceptor())
				.tools(
						executeShellCommand,
						executePythonCode,
						viewTextFile,
						searchUsers,
						tencentWebSearch,
						wecomSendMarkdown,
						wecomListChats,
						wecomUploadImage,
						wecomSendImage,
						sqlAstParser,
						nlToSqlConverter,
						sqlExecutor
				)
				.build();
	}

	@Bean
	public MemorySaver memorySaver() {
		return new MemorySaver();
	}

	@Bean
	public SkillRegistry skillRegistry() {
		return FileSystemSkillRegistry.builder()
				.projectSkillsDirectory(System.getProperty("user.dir") + "/skills")
				.build();
	}

	// Tool: execute_shell_command
	@Bean
	public ToolCallback executeShellCommand() {
		String workspaceRoot = System.getProperty("user.dir");
		return ShellTool.builder(workspaceRoot)
				.withName("execute_shell_command")
				.withDescription("Execute a shell command inside a persistent session. Before running a command, " +
						"confirm the working directory is correct (e.g., inspect with `ls` or `pwd`) and ensure " +
						"any parent directories exist. Prefer absolute paths and quote paths containing spaces, " +
						"such as `cd \"/path/with spaces\"`. Chain multiple commands with `&&` or `;` instead of " +
						"embedding newlines. Avoid unnecessary `cd` usage unless explicitly required so the " +
						"session remains stable. Outputs may be truncated when they become very large, and long " +
						"running commands will be terminated once their configured timeout elapses.")
				.build();
	}

	// Tool: execute_python_code
	@Bean
	public ToolCallback executePythonCode() {
		return FunctionToolCallback.builder("execute_python_code", new PythonTool())
				.description(PythonTool.DESCRIPTION)
				.inputType(PythonTool.PythonRequest.class)
				.build();
	}

	// Tool: view_text_file
	@Bean
	public ToolCallback viewTextFile() {
		ReadFileTool readFileTool = new ReadFileTool();
		return FunctionToolCallback.builder("view_text_file", readFileTool)
				.description("View the contents of a text file. The file_path parameter must be an absolute path. " +
						"You can specify offset and limit to read specific portions of the file. " +
						"By default, reads up to 500 lines starting from the beginning of the file.")
				.inputType(ReadFileTool.ReadFileRequest.class)
				.build();
	}

	// Tool: search_users
	@Bean
	public ToolCallback searchUsers(UserInfoTool userInfoTool) {
		return FunctionToolCallback.builder("search_users", userInfoTool)
				.description("查询用户信息。支持中文姓名、拼音、首字母等多种查询方式。例如：查询'张三'、'zhangsan'、'zs'都可以找到对应的用户。")
				.inputType(UserInfoTool.SearchRequest.class)
				.build();
	}

	// Tool: tencent_web_search
	@Bean
	public ToolCallback tencentWebSearch(TencentWebSearchTool tencentWebSearchTool) {
		return FunctionToolCallback.builder("tencent_web_search", tencentWebSearchTool)
				.description("腾讯联网搜索工具。用于搜索实时网络信息，如新闻、知识、数据等。支持自然语言查询，返回标题、摘要、链接等结构化结果。")
				.inputType(TencentWebSearchTool.SearchRequest.class)
				.build();
	}

	// Tool: wecom_send_markdown
	@Bean
	public ToolCallback wecomSendMarkdown(WeComMessageTool weComMessageTool) {
		return FunctionToolCallback.builder("wecom_send_markdown", weComMessageTool)
				.description(WeComMessageTool.DESCRIPTION)
				.inputType(WeComMessageTool.SendRequest.class)
				.build();
	}

	// Tool: wecom_list_chats
	@Bean
	public ToolCallback wecomListChats(WeComChatListTool weComChatListTool) {
		return FunctionToolCallback.builder("wecom_list_chats", weComChatListTool)
				.description(WeComChatListTool.DESCRIPTION)
				.inputType(WeComChatListTool.ListRequest.class)
				.build();
	}

	// Tool: wecom_upload_image
	@Bean
	public ToolCallback wecomUploadImage(WeComImageUploadTool weComImageUploadTool) {
		return FunctionToolCallback.builder("wecom_upload_image", weComImageUploadTool)
				.description(WeComImageUploadTool.DESCRIPTION)
				.inputType(WeComImageUploadTool.UploadRequest.class)
				.build();
	}

	// Tool: wecom_send_image
	@Bean
	public ToolCallback wecomSendImage(WeComImageSendTool weComImageSendTool) {
		return FunctionToolCallback.builder("wecom_send_image", weComImageSendTool)
				.description(WeComImageSendTool.DESCRIPTION)
				.inputType(WeComImageSendTool.SendRequest.class)
				.build();
	}

	// Tool: sql_ast_parser
	@Bean
	public ToolCallback sqlAstParser() {
		SqlAstTool sqlAstTool = new SqlAstTool();
		return FunctionToolCallback.builder("sql_ast_parser", sqlAstTool)
				.description("SQL抽象语法树解析工具。将SQL语句解析为抽象语法树(AST)，并输出WHERE条件部分的JSON格式逻辑树。支持MySQL方言，可处理包含AND、OR等逻辑运算符的复杂查询条件。")
				.inputType(SqlAstTool.SqlRequest.class)
				.build();
	}

	// Tool: nl_to_sql_converter
	@Bean
	public ToolCallback nlToSqlConverter() {
		NlToSqlTool nlToSqlTool = new NlToSqlTool();
		return FunctionToolCallback.builder("nl_to_sql_converter", nlToSqlTool)
				.description("自然语言转SQL查询工具。解析用户输入的自然语言查询条件，识别AND/OR等逻辑关系，将其转换为用户表的查询SQL，并输出WHERE条件部分的JSON格式逻辑树。支持中文字段名映射，如'年龄'映射为'age'，'城市'映射为'city'等。")
				.inputType(NlToSqlTool.Request.class)
				.build();
	}

	// Tool: sql_executor
	@Bean
	public ToolCallback sqlExecutor() {
		SqlExecutorTool sqlExecutorTool = new SqlExecutorTool();
		return FunctionToolCallback.builder("sql_executor", sqlExecutorTool)
				.description("SQL执行工具。在SQLite数据库（默认 data/nl2sql_demo.db，含 customer/policy/claim/benefit_payment 四张表）上执行SELECT查询并返回结果。仅允许单条SELECT语句，支持JOIN/聚合等复杂查询；结果最多返回50行，phone/id_card/email等敏感字段自动脱敏。")
				.inputType(SqlExecutorTool.Request.class)
				.build();
	}
}
