# 代码重构任务清单

## 概述

本文档记录了现有代码中不符合规范的部分，以及需要进行的重构任务。

## Tool 重构任务

### 1. UserInfoTool 重构

**当前问题**：
- 没有 `DESCRIPTION` 常量
- 使用普通类而不是 Record 类定义 Request
- 返回 String 而不是 Response 对象

**重构任务**：
- [ ] 添加 `DESCRIPTION` 常量
- [ ] 将 `SearchRequest` 改为 Record 类
- [ ] 创建 Response Record 类
- [ ] 修改 `apply` 方法返回 Response 对象

**优先级**：中

### 2. PythonTool 重构

**当前问题**：
- 使用普通类而不是 Record 类定义 Request
- 返回 String 而不是 Response 对象
- 使用 BiFunction 而不是 Function

**重构任务**：
- [ ] 将 `PythonRequest` 改为 Record 类
- [ ] 创建 Response Record 类
- [ ] 修改 `apply` 方法返回 Response 对象
- [ ] 考虑是否改为实现 Function 接口

**优先级**：低（功能正常，改动影响大）

### 3. TencentWebSearchTool 重构

**当前问题**：
- 使用普通类而不是 Record 类定义 Request
- 返回 String 而不是 Response 对象

**重构任务**：
- [ ] 将 `SearchRequest` 改为 Record 类
- [ ] 创建 Response Record 类
- [ ] 修改 `apply` 方法返回 Response 对象

**优先级**：低（功能正常，改动影响大）

## 符合规范的 Tool

### 4. SqlAstTool ✅

**状态**：符合规范

**符合项**：
- ✅ 有 `DESCRIPTION` 常量
- ✅ 使用 Record 类定义 Request 和 Response
- ✅ 实现 Function 接口
- ✅ 放置在正确的包下

### 5. NlToSqlTool ✅

**状态**：符合规范

**符合项**：
- ✅ 有 `DESCRIPTION` 常量
- ✅ 使用 Record 类定义 Request 和 Response
- ✅ 实现 Function 接口
- ✅ 放置在正确的包下

## Skill 重构任务

### 6. 所有 SKILL.md 文件 ✅

**状态**：符合规范

**符合项**：
- ✅ 有 YAML frontmatter
- ✅ 有 name 和 description 字段
- ✅ 有操作步骤
- ✅ 有使用示例
- ✅ 目录名使用 kebab-case

## 重构优先级

| 优先级 | 任务 | 影响范围 | 工作量 |
|--------|------|----------|--------|
| **高** | 无 | - | - |
| **中** | UserInfoTool 重构 | 小 | 小 |
| **低** | PythonTool 重构 | 中 | 中 |
| **低** | TencentWebSearchTool 重构 | 中 | 中 |

## 重构建议

### 短期（1-2周）

1. 重构 UserInfoTool，使其符合规范
2. 为其他 Tool 添加 DESCRIPTION 常量

### 中期（1-2月）

1. 逐步重构 PythonTool 和 TencentWebSearchTool
2. 为所有 Tool 添加单元测试

### 长期（3-6月）

1. 建立代码审查机制，确保新代码符合规范
2. 定期review和更新规范

## 注意事项

1. **向后兼容**：重构时确保不破坏现有功能
2. **逐步迁移**：不要一次性重构所有代码
3. **测试验证**：重构后运行完整的测试套件
4. **文档更新**：重构后更新相关文档
