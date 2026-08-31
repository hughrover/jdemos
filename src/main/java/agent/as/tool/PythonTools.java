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

import agent.common.tool.python.PythonTool;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

/**
 * Python 代码执行工具适配器（AgentScope 版），委托 agent.common 的 PythonTool。
 * PythonTool 的 ToolContext 参数未被使用，传 null 即可。
 */
public class PythonTools {

	private final PythonTool pythonTool = new PythonTool();

	@Tool(name = "execute_python_code", description = PythonTool.DESCRIPTION)
	public String executePythonCode(
			@ToolParam(name = "code", description = "要执行的Python代码") String code) {
		return pythonTool.apply(new PythonTool.PythonRequest(code), null);
	}
}
