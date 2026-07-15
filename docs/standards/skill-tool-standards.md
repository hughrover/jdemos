# Skill 和 Tool 实现规范

## 概述

本文档定义了项目中 Skill（技能）和 Tool（工具）的实现规范，明确两者的职责边界、目录结构、命名规则和实现方式。

## 核心概念

### Tool（工具）

**定义**：Tool 是 Java 类，负责实现具体的功能逻辑。

**职责**：
- 实现单一、明确的功能
- 提供可复用的功能接口
- 支持单元测试

**特征**：
- 是一个 Java 类
- 实现 `Function<Request, Response>` 接口
- 包含 `DESCRIPTION` 常量
- 使用 Record 类定义请求和响应

### Skill（技能）

**定义**：Skill 是 SKILL.md 文件，负责定义触发条件和使用说明。

**职责**：
- 定义何时触发功能
- 说明如何使用工具
- 描述业务流程

**特征**：
- 是一个 Markdown 文件
- 包含 YAML frontmatter
- 定义触发关键词
- 提供使用示例

## 职责边界

| 维度 | Tool | Skill |
|------|------|-------|
| **形式** | Java 类 | SKILL.md 文件 |
| **职责** | 实现功能 | 定义流程 |
| **位置** | `src/main/java/.../tools/` | `skills/` |
| **命名** | `{功能}Tool.java` | `SKILL.md` |
| **测试** | 单元测试 | 集成测试 |

## 目录结构

### Tool 目录结构

```
src/main/java/agent/demo/agent/tools/
├── sql/                          # SQL相关工具
│   └── SqlAstTool.java
├── nl/                           # 自然语言相关工具
│   └── NlToSqlTool.java
├── tencent/                      # 腾讯相关工具
│   └── TencentWebSearchTool.java
└── ...                           # 其他功能模块
```

**规范**：
- 按功能模块分包
- 包名使用小写字母
- 每个工具类独立文件

### Skill 目录结构

```
skills/
├── sql-ast-parser/               # SQL解析技能
│   └── SKILL.md
├── nl-to-sql-converter/          # 自然语言查询技能
│   └── SKILL.md
├── branch-icebreaker/            # 网点破冰话术技能
│   └── SKILL.md
└── ...                           # 其他技能
```

**规范**：
- 每个技能一个目录
- 目录名使用 kebab-case
- 配置文件名为 `SKILL.md`

## 命名规范

### Tool 命名规范

| 元素 | 格式 | 示例 |
|------|------|------|
| **类名** | `{功能}Tool` | `SqlAstTool` |
| **包名** | `tools.{模块}` | `tools.sql` |
| **Bean 方法** | `{功能}Tool()` | `sqlAstParser()` |
| **注册名** | `{功能}_{操作}` | `sql_ast_parser` |

### Skill 命名规范

| 元素 | 格式 | 示例 |
|------|------|------|
| **目录名** | `{功能}-{操作}` | `sql-ast-parser` |
| **配置文件** | `SKILL.md` | `SKILL.md` |
| **name 字段** | `{功能}-{操作}` | `sql-ast-parser` |

## 实现规范

### Tool 实现规范

```java
package agent.demo.agent.tools.{module};

import java.util.function.Function;

/**
 * {功能}工具
 * {功能描述}
 */
public class {功能}Tool implements Function<{功能}Tool.Request, {功能}Tool.Response> {

    public static final String DESCRIPTION = """
            {工具描述}
            """;

    @Override
    public Response apply(Request request) {
        // 实现逻辑
    }

    /**
     * 请求记录类
     */
    public record Request({参数}) {}

    /**
     * 响应记录类
     */
    public record Response({结果}) {}
}
```

### Skill 配置规范

```markdown
---
name: {功能}-{操作}
description: {触发条件描述}
---

# {技能名称}指南

## 概述
{功能概述}

## 操作步骤
{详细步骤}

## 使用示例
{示例}

## 查询流程
{流程图}

## 质量要求
{要求}
```

## 注册规范

### Tool 注册

在 `ChatbotAgent.java` 中注册 Tool Bean：

```java
@Bean
public ToolCallback {功能}Tool() {
    {功能}Tool tool = new {功能}Tool();
    return FunctionToolCallback.builder("{注册名}", tool)
            .description("{描述}")
            .inputType({功能}Tool.Request.class)
            .build();
}
```

### Skill 注册

Skill 通过 `FileSystemSkillRegistry` 自动加载，无需手动注册。

## 测试规范

### Tool 测试

```java
class {功能}ToolTest {

    private {功能}Tool tool;

    @BeforeEach
    void setUp() {
        tool = new {功能}Tool();
    }

    @Test
    void test正常场景() {
        // 测试用例
    }

    @Test
    void test异常场景() {
        // 测试用例
    }
}
```

## 审查清单

### Tool 审查清单

- [ ] 类名以 `Tool` 结尾
- [ ] 实现 `Function<Request, Response>` 接口
- [ ] 包含 `DESCRIPTION` 常量
- [ ] 使用 Record 类定义请求和响应
- [ ] 放置在正确的包下
- [ ] 有对应的单元测试

### Skill 审查清单

- [ ] 目录名使用 kebab-case
- [ ] 配置文件名为 `SKILL.md`
- [ ] 包含 YAML frontmatter
- [ ] 定义清晰的触发条件
- [ ] 提供使用示例
- [ ] 包含查询流程

## 常见错误

### ❌ 错误示例

1. **将 Tool 放在 skills 包下**
   ```
   ❌ agent.demo.agent.skills.nl.NlToSqlConverter
   ✅ agent.demo.agent.tools.nl.NlToSqlTool
   ```

2. **Skill 包含实现代码**
   ```
   ❌ 在 SKILL.md 中编写 Java 代码
   ✅ 在 SKILL.md 中描述如何调用 Tool
   ```

3. **命名不规范**
   ```
   ❌ SqlParser（缺少 Tool 后缀）
   ✅ SqlAstTool
   ```

## 参考资料

- [Tool 实现指南](tool-implementation-guide.md)
- [Skill 配置指南](skill-configuration-guide.md)
- [代码模板](../../templates/)
