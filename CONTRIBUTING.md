# 贡献指南

感谢您对本项目的贡献！本文档将帮助您了解如何参与项目开发。

## 目录

- [开发环境](#开发环境)
- [代码规范](#代码规范)
- [Skill 开发](#skill-开发)
- [Tool 开发](#tool-开发)
- [提交规范](#提交规范)
- [代码审查](#代码审查)

## 开发环境

### 前置要求

- Java 17+
- Maven 3.6+
- IDE（推荐 IntelliJ IDEA）

### 环境配置

1. 克隆项目
```bash
git clone <repository-url>
cd jdemos
```

2. 安装依赖
```bash
mvn clean install
```

3. 运行项目
```bash
mvn spring-boot:run
```

## 代码规范

### Java 代码规范

- 使用 4 空格缩进
- 类名使用 PascalCase
- 方法名使用 camelCase
- 常量使用 UPPER_SNAKE_CASE
- 添加 JavaDoc 注释

### 命名规范

| 元素 | 格式 | 示例 |
|------|------|------|
| 类名 | PascalCase | `SqlAstTool` |
| 方法名 | camelCase | `apply()` |
| 常量 | UPPER_SNAKE_CASE | `DESCRIPTION` |
| 包名 | 小写 | `agent.demo.agent.tools` |

## Skill 开发

### 什么是 Skill？

Skill 是 SKILL.md 文件，负责定义触发条件和使用说明。Skill 不包含实现代码，只描述如何使用 Tool。

### Skill 开发流程

1. **创建目录**
```bash
mkdir -p skills/{skill-name}
```

2. **创建 SKILL.md**
```bash
cp templates/SKILL.md.template skills/{skill-name}/SKILL.md
```

3. **编辑 SKILL.md**
   - 修改 YAML frontmatter
   - 添加操作步骤
   - 添加使用示例

4. **测试 Skill**
   - 验证触发条件
   - 验证使用流程

### Skill 规范

- 目录名使用 kebab-case
- 配置文件名为 `SKILL.md`
- 包含 YAML frontmatter（name、description）
- 定义清晰的触发条件
- 提供使用示例

### Skill 示例

```markdown
---
name: my-skill
description: 当用户需要xxx时使用此技能。
---

# 我的技能指南

## 概述
技能描述

## 操作步骤
详细步骤

## 使用示例
示例
```

## Tool 开发

### 什么是 Tool？

Tool 是 Java 类，负责实现具体的功能逻辑。Tool 提供可复用的功能接口，支持单元测试。

### Tool 开发流程

1. **创建包结构**
```bash
mkdir -p src/main/java/agent/demo/agent/tools/{module}
```

2. **创建 Tool 类**
```bash
cp templates/ToolTemplate.java src/main/java/agent/demo/agent/tools/{module}/{功能}Tool.java
```

3. **实现功能逻辑**
   - 修改类名和包名
   - 实现 `apply` 方法
   - 定义 Request 和 Response

4. **注册 Tool Bean**
   - 在 `ChatbotAgent.java` 中添加 Bean 定义

5. **编写单元测试**
```bash
cp templates/ToolTestTemplate.java src/test/java/agent/demo/agent/tools/{module}/{功能}ToolTest.java
```

### Tool 规范

- 类名以 `Tool` 结尾
- 实现 `Function<Request, Response>` 接口
- 包含 `DESCRIPTION` 常量
- 使用 Record 类定义 Request 和 Response
- 放置在正确的包下

### Tool 示例

```java
package agent.demo.agent.tools.my;

import java.util.function.Function;

public class MyTool implements Function<MyTool.Request, MyTool.Response> {

    public static final String DESCRIPTION = """
            我的工具描述。
            """;

    @Override
    public Response apply(Request request) {
        // 实现逻辑
        return new Response(true, "成功", request.input());
    }

    public record Request(String input) {}
    public record Response(boolean success, String message, String result) {}
}
```

## 提交规范

### 提交信息格式

```
<type>(<scope>): <subject>

<body>

<footer>
```

### Type 类型

- `feat`: 新功能
- `fix`: 修复 bug
- `docs`: 文档更新
- `style`: 代码格式调整
- `refactor`: 重构
- `test`: 测试相关
- `chore`: 构建/工具相关

### 示例

```
feat(sql-tool): 添加SQL解析工具

- 实现SQL到AST的转换
- 支持WHERE条件提取
- 添加单元测试

Closes #123
```

## 代码审查

### 审查清单

#### Tool 审查

- [ ] 类名以 `Tool` 结尾
- [ ] 实现 `Function<Request, Response>` 接口
- [ ] 包含 `DESCRIPTION` 常量
- [ ] 使用 Record 类定义 Request 和 Response
- [ ] 放置在正确的包下
- [ ] 有对应的单元测试

#### Skill 审查

- [ ] 目录名使用 kebab-case
- [ ] 配置文件名为 `SKILL.md`
- [ ] 包含 YAML frontmatter
- [ ] 定义清晰的触发条件
- [ ] 提供使用示例

### 审查流程

1. 提交 Pull Request
2. 等待代码审查
3. 根据反馈修改代码
4. 审查通过后合并

## 常见问题

### Q: 如何选择创建 Skill 还是 Tool？

A: 
- 如果是功能实现，创建 Tool
- 如果是流程定义，创建 Skill

### Q: Tool 可以调用其他 Tool 吗？

A: 可以。Tool 可以通过依赖注入调用其他 Tool。

### Q: Skill 可以包含实现代码吗？

A: 不可以。Skill 只定义触发条件和使用说明，实现代码放在 Tool 中。

## 参考资料

- [Skill 和 Tool 实现规范](docs/standards/skill-tool-standards.md)
- [Tool 实现指南](docs/standards/tool-implementation-guide.md)
- [Skill 配置指南](docs/standards/skill-configuration-guide.md)
- [代码模板](templates/)
