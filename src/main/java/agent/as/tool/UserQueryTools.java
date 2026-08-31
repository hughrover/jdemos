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
package agent.as.tool;

import agent.common.tool.UserInfoTool;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

/**
 * 客户查询工具适配器（AgentScope 版），委托 agent.common 的 UserInfoTool。
 */
public class UserQueryTools {

	private final UserInfoTool userInfoTool;

	public UserQueryTools(UserInfoTool userInfoTool) {
		this.userInfoTool = userInfoTool;
	}

	@Tool(name = "search_users", description = "查询用户信息。支持中文姓名、拼音、首字母等多种查询方式。"
			+ "例如：查询'张三'、'zhangsan'、'zs'都可以找到对应的用户。")
	public String searchUsers(
			@ToolParam(name = "query", description = "查询关键词，支持中文姓名、拼音、拼音首字母") String query) {
		return userInfoTool.apply(new UserInfoTool.SearchRequest(query));
	}
}
