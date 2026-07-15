# 新功能开发流程

## 概述

本文档定义了新功能的开发流程，确保代码质量和一致性。

## 开发流程

### 1. 需求分析

**目标**：明确功能需求和实现方案

**步骤**：
- 理解用户需求
- 确定功能范围
- 选择实现方式（Skill、Tool 或两者结合）

**输出**：
- 需求文档
- 技术方案

### 2. 设计阶段

**目标**：设计功能架构和接口

**步骤**：
- 设计 Tool 接口（如果需要）
- 设计 Skill 配置（如果需要）
- 定义数据结构
- 设计错误处理

**输出**：
- 设计文档
- 接口定义

### 3. 实现阶段

**目标**：编写代码实现功能

#### Tool 开发流程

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

#### Skill 开发流程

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

### 4. 测试阶段

**目标**：验证功能正确性

**步骤**：
- 运行单元测试
- 进行集成测试
- 验证边界条件
- 测试异常场景

**输出**：
- 测试报告
- 测试覆盖率

### 5. 代码审查

**目标**：确保代码质量

**步骤**：
- 提交 Pull Request
- 按检查清单审查
- 记录问题和建议
- 修改代码

**输出**：
- 审查报告
- 改进建议

### 6. 合并部署

**目标**：将代码合并到主分支

**步骤**：
- 解决冲突
- 运行 CI/CD
- 合并代码
- 部署验证

**输出**：
- 部署报告
- 验证结果

## 开发规范

### Tool 开发规范

1. **命名规范**
   - 类名：`{功能}Tool`
   - 包名：`agent.demo.agent.tools.{module}`
   - Bean 名：`{功能}Tool`

2. **接口规范**
   - 实现 `Function<Request, Response>` 接口
   - 包含 `DESCRIPTION` 常量
   - 使用 Record 类定义 Request 和 Response

3. **实现规范**
   - 有参数验证
   - 有异常处理
   - 有日志记录
   - 返回有意义的错误消息

### Skill 开发规范

1. **目录规范**
   - 目录名：kebab-case
   - 配置文件：`SKILL.md`
   - 位置：`skills/`

2. **配置规范**
   - 有 YAML frontmatter
   - 有 `name` 和 `description`
   - 定义触发条件

3. **内容规范**
   - 有概述
   - 有操作步骤
   - 有使用示例
   - 有查询流程

## 工具和模板

### 代码模板

- [Tool 类模板](../../templates/ToolTemplate.java)
- [Skill 配置模板](../../templates/SKILL.md.template)
- [Tool 测试模板](../../templates/ToolTestTemplate.java)

### 文档模板

- [规范文档](skill-tool-standards.md)
- [Tool 实现指南](tool-implementation-guide.md)
- [Skill 配置指南](skill-configuration-guide.md)

### 检查清单

- [代码审查检查清单](code-review-checklist.md)

## 常见问题

### Q: 如何选择开发 Skill 还是 Tool？

A: 
- 如果是功能实现，开发 Tool
- 如果是流程定义，开发 Skill
- 通常两者结合使用

### Q: 开发周期多长？

A: 
- 小功能：1-3 天
- 中等功能：1-2 周
- 大功能：2-4 周

### Q: 如何处理技术债务？

A: 
- 记录技术债务
- 定期清理
- 优先处理高优先级问题

## 最佳实践

1. **小步快跑**：将大功能拆分为小任务
2. **测试驱动**：先写测试，再写实现
3. **持续集成**：频繁提交和合并代码
4. **代码审查**：每次提交都进行审查
5. **文档先行**：先写文档，再写代码
