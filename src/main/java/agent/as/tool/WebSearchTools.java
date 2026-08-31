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

import agent.common.tool.tencent.TencentWebSearchTool;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

/**
 * 联网搜索工具适配器（AgentScope 版），委托 agent.common 的 TencentWebSearchTool。
 */
public class WebSearchTools {

	private final TencentWebSearchTool tencentWebSearchTool;

	public WebSearchTools(TencentWebSearchTool tencentWebSearchTool) {
		this.tencentWebSearchTool = tencentWebSearchTool;
	}

	@Tool(name = "tencent_web_search", description = "腾讯联网搜索工具。用于搜索实时网络信息，"
			+ "如新闻、知识、数据等。支持自然语言查询，返回标题、摘要、链接等结构化结果。")
	public String tencentWebSearch(
			@ToolParam(name = "query", description = "搜索关键词或自然语言问题") String query) {
		return tencentWebSearchTool.apply(new TencentWebSearchTool.SearchRequest(query));
	}
}
