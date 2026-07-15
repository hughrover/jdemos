---
name: sql-ast-parser
description: 当用户需要解析SQL语句并查看其抽象语法树(AST)时使用此技能。适用于SQL调试、SQL结构分析、WHERE条件提取等场景。当用户提到SQL解析、AST、抽象语法树、SQL结构分析、WHERE条件提取等内容时，触发此技能。
---

# SQL抽象语法树解析指南

## 概述

本技能提供SQL语句的抽象语法树(AST)解析功能，可以：
1. **解析SQL语句** - 将SQL转换为AST结构
2. **提取WHERE条件** - 只输出WHERE条件部分
3. **输出JSON格式逻辑树** - 将AST转换为结构化的JSON格式，便于程序处理
4. **支持MySQL方言** - 兼容MySQL特有语法

## 重要说明：使用SQL解析工具

**必须使用 `sql_ast_parser` 工具进行SQL解析，不要创建单独的工具或脚本。**

## 操作步骤

### 第一步：识别用户意图

从用户输入中判断是否需要SQL解析功能：

**触发关键词**：
- SQL解析、AST、抽象语法树
- SQL结构分析、WHERE条件提取
- 解析SQL、查看SQL结构
- SQL调试、SQL表达式

### 第二步：获取SQL语句

从用户输入中提取SQL语句：

```
用户：帮我解析这条SQL：SELECT * FROM users WHERE age > 30 AND city = '上海'
提取：sql="SELECT * FROM users WHERE age > 30 AND city = '上海'"

用户：分析一下这个查询的WHERE条件：SELECT name, age FROM customers WHERE status = 'active' ORDER BY name
提取：sql="SELECT name, age FROM customers WHERE status = 'active' ORDER BY name"
```

### 第三步：调用SQL解析工具

使用 `sql_ast_parser` 工具解析SQL：

```
sql_ast_parser(sql="SELECT * FROM users WHERE age > 30 AND city = '上海'")
```

### 第四步：生成解析报告

将解析结果整理为结构化报告：

```markdown
# SQL解析报告

## 📝 原始SQL
```sql
{原始SQL语句}
```

## 🌳 WHERE条件JSON逻辑树
```json
{WHERE条件的JSON格式逻辑树}
```

## 📊 表达式分析
- **逻辑运算符**: {识别到的AND/OR}
- **比较运算符**: {识别到的比较运算符}
- **字段**: {涉及的字段名}
- **值**: {比较的值}

## 💡 解析说明
{对JSON逻辑树结构的解释说明}
```

## 使用示例

### 解析简单查询

```
用户：解析这条SQL：SELECT * FROM users WHERE age > 30
步骤：sql_ast_parser(sql="SELECT * FROM users WHERE age > 30")
→ 输出JSON逻辑树：
{
  "expression": {
    "type": "GT",
    "left": {"type": "Column", "value": "age"},
    "right": {"type": "Literal", "value": 30}
  }
}
→ 生成解析报告
```

### 解析包含AND的查询

```
用户：分析这个SQL的WHERE条件：SELECT * FROM users WHERE age > 30 AND city = '上海'
步骤：sql_ast_parser(sql="SELECT * FROM users WHERE age > 30 AND city = '上海'")
→ 输出JSON逻辑树：
{
  "expression": {
    "type": "And",
    "left": {
      "type": "GT",
      "left": {"type": "Column", "value": "age"},
      "right": {"type": "Literal", "value": 30}
    },
    "right": {
      "type": "EQ",
      "left": {"type": "Column", "value": "city"},
      "right": {"type": "Literal", "value": "上海"}
    }
  }
}
→ 生成解析报告
```

### 解析复杂查询

```
用户：帮我看看这个查询的结构：SELECT * FROM users WHERE (age > 30 AND city = '上海') OR status = 'active'
步骤：sql_ast_parser(sql="SELECT * FROM users WHERE (age > 30 AND city = '上海') OR status = 'active'")
→ 输出JSON逻辑树：
{
  "expression": {
    "type": "Or",
    "left": {
      "type": "And",
      "left": {
        "type": "GT",
        "left": {"type": "Column", "value": "age"},
        "right": {"type": "Literal", "value": 30}
      },
      "right": {
        "type": "EQ",
        "left": {"type": "Column", "value": "city"},
        "right": {"type": "Literal", "value": "上海"}
      }
    },
    "right": {
      "type": "EQ",
      "left": {"type": "Column", "value": "status"},
      "right": {"type": "Literal", "value": "active"}
    }
  }
}
→ 生成解析报告
```

## 查询流程

```
用户输入: "解析这条SQL：SELECT * FROM users WHERE age > 30 AND city = '上海'"
    │
    ▼
┌─────────────────────────────────────────┐
│ 第一步：识别用户意图                    │
│ 关键词：解析、SQL、WHERE条件            │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第二步：提取SQL语句                     │
│ sql="SELECT * FROM users WHERE age > 30 │
│      AND city = '上海'"                 │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第三步：调用SQL解析工具                 │
│ sql_ast_parser(sql="...")               │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第四步：生成解析报告                    │
│ - 原始SQL                               │
│ - WHERE条件AST                          │
│ - 表达式分析                            │
│ - 解析说明                              │
└─────────────────────────────────────────┘
    │
    ▼
返回Markdown格式的SQL解析报告
```

## 支持的SQL特性

### 比较运算符
- `>` 大于 → GT
- `>=` 大于等于 → GTE
- `<` 小于 → LT
- `<=` 小于等于 → LTE
- `=` 等于 → EQ
- `!=` 不等于 → NEQ

### 逻辑运算符
- `AND` 逻辑与 → And
- `OR` 逻辑或 → Or

### 数据类型
- 整数：`age > 30` → `{"type": "Literal", "value": 30}`
- 字符串：`city = '上海'` → `{"type": "Literal", "value": "上海"}`
- 浮点数：`price > 99.99` → `{"type": "Literal", "value": 99.99}`

### JSON节点结构

所有节点都包含`type`字段：
- **叶子节点**：Column、Literal - 只有type和value字段
- **运算符节点**：And、Or、GT、GTE、LT、LTE、EQ、NEQ - 有type、left、right字段

示例：
```json
{
  "type": "GT",
  "left": {"type": "Column", "value": "age"},
  "right": {"type": "Literal", "value": 30}
}
```

## 错误处理

### SQL语法错误
如果SQL语法错误，工具会返回错误信息：
```
❌ SQL语法错误: Encountered unexpected token: "WHERE" "age"
```

### 无WHERE条件
如果SQL没有WHERE条件：
```
✅ SQL解析成功，但没有WHERE条件
```

## 质量要求

1. **准确解析**：正确识别SQL语法结构
2. **清晰输出**：AST结构易于理解
3. **错误提示**：语法错误时提供明确提示
4. **格式规范**：输出格式统一规范

## 数据说明

- 支持标准SQL语法
- 兼容MySQL方言
- 只解析SELECT语句的WHERE条件
- 不支持子查询和JOIN操作
