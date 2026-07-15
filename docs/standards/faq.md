# 常见问题解答（FAQ）

## 概念相关

### Q1: 什么是 Skill？

**A**: Skill 是 SKILL.md 文件，负责定义触发条件和使用说明。Skill 不包含实现代码，只描述如何使用 Tool。

### Q2: 什么是 Tool？

**A**: Tool 是 Java 类，负责实现具体的功能逻辑。Tool 提供可复用的功能接口，支持单元测试。

### Q3: Skill 和 Tool 的区别是什么？

**A**: 
- **Skill**：定义"做什么"（业务流程）
- **Tool**：定义"怎么做"（实现细节）

### Q4: Skill 可以包含实现代码吗？

**A**: 不可以。Skill 只定义触发条件和使用说明，实现代码放在 Tool 中。

### Q5: Tool 可以调用其他 Tool 吗？

**A**: 可以。Tool 可以通过依赖注入调用其他 Tool。

## 开发相关

### Q6: 如何选择创建 Skill 还是 Tool？

**A**: 
- 如果是功能实现，创建 Tool
- 如果是流程定义，创建 Skill
- 通常两者结合使用

### Q7: Tool 类名必须以 `Tool` 结尾吗？

**A**: 是的。这是命名规范，便于识别和管理。

### Q8: Tool 必须实现 `Function` 接口吗？

**A**: 是的。Tool 必须实现 `Function<Request, Response>` 接口。

### Q9: Tool 必须有 `DESCRIPTION` 常量吗？

**A**: 是的。`DESCRIPTION` 常量用于智能体注册。

### Q10: Tool 的 Request 和 Response 必须用 Record 类吗？

**A**: 是的。Record 类确保数据不可变，便于测试和复用。

### Q11: Skill 目录名必须用 kebab-case 吗？

**A**: 是的。这是命名规范，便于识别和管理。

### Q12: Skill 配置文件必须叫 `SKILL.md` 吗？

**A**: 是的。这是配置规范，FileSystemSkillRegistry 会自动加载。

### Q13: Skill 必须有 YAML frontmatter 吗？

**A**: 是的。YAML frontmatter 包含 `name` 和 `description` 字段。

## 注册相关

### Q14: 如何注册 Tool Bean？

**A**: 在 `ChatbotAgent.java` 中添加 Bean 定义：

```java
@Bean
public ToolCallback myTool() {
    MyTool tool = new MyTool();
    return FunctionToolCallback.builder("my_tool", tool)
            .description("我的工具描述")
            .inputType(MyTool.Request.class)
            .build();
}
```

### Q15: Skill 需要手动注册吗？

**A**: 不需要。Skill 通过 `FileSystemSkillRegistry` 自动加载。

### Q16: Tool 注册名有什么规范？

**A**: Tool 注册名使用 snake_case 格式，如 `sql_ast_parser`。

## 测试相关

### Q17: Tool 必须有单元测试吗？

**A**: 是的。每个 Tool 都应该有对应的单元测试。

### Q18: 如何测试 Tool？

**A**: 使用 JUnit 编写单元测试：

```java
@Test
void test正常场景() {
    MyTool.Request request = new MyTool.Request("test");
    MyTool.Response response = tool.apply(request);
    assertTrue(response.success());
}
```

### Q19: 如何测试 Skill？

**A**: Skill 通过集成测试验证，测试触发条件和使用流程。

## 错误处理相关

### Q20: Tool 如何处理错误？

**A**: Tool 应该：
1. 在 `apply` 方法开始时验证参数
2. 使用 try-catch 处理异常
3. 返回有意义的错误消息

### Q21: Tool 的 Response 必须有 `success` 字段吗？

**A**: 是的。`success` 字段表示操作是否成功。

### Q22: Tool 的 Response 必须有 `message` 字段吗？

**A**: 是的。`message` 字段包含状态消息。

## 规范相关

### Q23: 在哪里查看规范文档？

**A**: 规范文档位于 `docs/standards/` 目录下：
- [skill-tool-standards.md](skill-tool-standards.md) - 主规范文档
- [tool-implementation-guide.md](tool-implementation-guide.md) - Tool 实现指南
- [skill-configuration-guide.md](skill-configuration-guide.md) - Skill 配置指南

### Q24: 在哪里查看代码模板？

**A**: 代码模板位于 `templates/` 目录下：
- [ToolTemplate.java](../../templates/ToolTemplate.java) - Tool 类模板
- [SKILL.md.template](../../templates/SKILL.md.template) - Skill 配置模板
- [ToolTestTemplate.java](../../templates/ToolTestTemplate.java) - Tool 测试模板

### Q25: 如何参与规范制定？

**A**: 
1. 阅读现有规范
2. 提出改进建议
3. 参与讨论
4. 提交 Pull Request

## 工具相关

### Q26: 如何使用 SqlAstTool？

**A**: 
```java
SqlAstTool tool = new SqlAstTool();
SqlAstTool.Request request = new SqlAstTool.Request("SELECT * FROM users WHERE age > 30");
SqlAstTool.Response response = tool.apply(request);
```

### Q27: 如何使用 NlToSqlTool？

**A**: 
```java
NlToSqlTool tool = new NlToSqlTool();
NlToSqlTool.Request request = new NlToSqlTool.Request("年龄大于30且城市是上海");
NlToSqlTool.Response response = tool.apply(request);
```

### Q28: 如何使用 UserInfoTool？

**A**: 
```java
UserInfoTool tool = new UserInfoTool(userInfoService);
UserInfoTool.SearchRequest request = new UserInfoTool.SearchRequest("张三");
String result = tool.apply(request);
```

## 其他问题

### Q29: 规范会更新吗？

**A**: 是的。规范会根据项目发展和团队反馈持续更新。

### Q30: 如何报告规范问题？

**A**: 
1. 创建 Issue
2. 描述问题
3. 提出建议
4. 参与讨论

### Q31: 规范适用于所有项目吗？

**A**: 规范主要适用于本项目，其他项目可以参考但不必完全遵循。

### Q32: 如何处理历史代码？

**A**: 
- 新代码必须遵守规范
- 旧代码逐步重构
- 不强制要求一次性迁移
