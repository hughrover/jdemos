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

import agent.common.tool.nl.NlToSqlTool;
import agent.common.tool.sql.SqlAstTool;
import agent.common.tool.sql.SqlExecutorTool;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

/**
 * NL2SQL 相关工具适配器（AgentScope 版）。
 *
 * <p>委托 agent.common 下的 SqlExecutorTool / SqlAstTool / NlToSqlTool，
 * 工具名与 skills/ 目录中 SKILL.md 的引用保持一致。
 */
public class SqlTools {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private final SqlExecutorTool sqlExecutorTool = new SqlExecutorTool();
	private final SqlAstTool sqlAstTool = new SqlAstTool();
	private final NlToSqlTool nlToSqlTool = new NlToSqlTool();

	@Tool(name = "sql_executor", description = "SQL执行工具。在SQLite数据库（默认 data/nl2sql_demo.db，"
			+ "含 customer/policy/claim/benefit_payment 四张表）上执行SELECT查询并返回结果。"
			+ "仅允许单条SELECT语句，支持JOIN/聚合等复杂查询；结果最多返回50行，"
			+ "phone/id_card/email等敏感字段自动脱敏。")
	public String sqlExecutor(
			@ToolParam(name = "sql", description = "要执行的单条SELECT语句") String sql,
			@ToolParam(name = "dbPath", description = "SQLite数据库路径，可空，默认 data/nl2sql_demo.db",
					required = false) String dbPath) {
		return toJson(sqlExecutorTool.apply(new SqlExecutorTool.Request(sql, dbPath)));
	}

	@Tool(name = "sql_ast_parser", description = "SQL抽象语法树解析工具。将SQL语句解析为抽象语法树(AST)，"
			+ "并输出WHERE条件部分的JSON格式逻辑树。支持MySQL方言，可处理包含AND、OR等逻辑运算符的复杂查询条件。")
	public String sqlAstParser(
			@ToolParam(name = "sql", description = "要解析的SQL语句") String sql) {
		return toJson(sqlAstTool.apply(new SqlAstTool.SqlRequest(sql)));
	}

	@Tool(name = "nl_to_sql_converter", description = "自然语言转SQL查询工具。解析用户输入的自然语言查询条件，"
			+ "识别AND/OR等逻辑关系，将其转换为用户表的查询SQL，并输出WHERE条件部分的JSON格式逻辑树。"
			+ "支持中文字段名映射，如'年龄'映射为'age'，'城市'映射为'city'等。")
	public String nlToSqlConverter(
			@ToolParam(name = "input", description = "自然语言查询条件，如：年龄大于30岁且城市是北京") String input,
			@ToolParam(name = "table", description = "目标表名（users/customer/policy/claim/benefit_payment），缺省为 users",
					required = false) String table) {
		return toJson(nlToSqlTool.apply(new NlToSqlTool.Request(input, table)));
	}

	private static String toJson(Object response) {
		try {
			return MAPPER.writeValueAsString(response);
		}
		catch (Exception e) {
			return "结果序列化失败: " + e.getMessage();
		}
	}
}
