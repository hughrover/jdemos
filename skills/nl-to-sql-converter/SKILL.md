---
name: nl-to-sql-converter
description: 当用户需要通过自然语言描述查询条件时使用此技能。适用于用中文描述查询需求，如"年龄大于30且城市是上海"，系统会自动转换为SQL并输出抽象语法树，并可在SQLite数据库上真实执行查询验证结果。支持 users/customer(客户)、policy(保单)、claim(理赔)、benefit_payment(给付) 四张表，敏感字段自动脱敏。当用户提到自然语言查询、条件查询、查询用户、筛选数据等内容时，触发此技能。
---

# 自然语言转SQL查询指南

## 概述

本技能将用户的自然语言查询条件转换为SQL语句，并输出WHERE条件部分的JSON格式逻辑树。支持：
1. **逻辑关系识别** - 识别"且"、"或"等逻辑关系词
2. **比较运算符识别** - 识别"大于"、"小于"、"等于"等比较词
3. **字段名映射** - 将中文字段名映射为英文字段名
4. **SQL生成** - 生成完整的查询SQL
5. **JSON逻辑树输出** - 输出WHERE条件的JSON格式逻辑树，便于程序处理

## 重要说明：使用自然语言查询工具

**必须使用 `nl_to_sql_converter` 工具进行自然语言查询，不要创建单独的工具或脚本。**

## 操作步骤

### 第一步：识别用户意图

从用户输入中判断是否需要自然语言查询功能：

**触发关键词**：
- 查询、筛选、查找
- 条件、满足、符合
- 年龄大于、城市是、状态不是
- 且、或、并且、或者

### 第二步：提取查询条件

从用户输入中提取自然语言查询条件：

```
用户：帮我查询年龄大于30且城市是上海的用户
提取：input="年龄大于30且城市是上海"

用户：筛选出职业是工程师或者产品经理的人
提取：input="职业是工程师或者产品经理"

用户：查找状态不是无效的客户
提取：input="状态不是无效"
```

### 第三步：调用自然语言查询工具

使用 `nl_to_sql_converter` 工具解析自然语言（table 缺省为 users）：

```
nl_to_sql_converter(input="年龄大于30且城市是上海")
nl_to_sql_converter(input="险种类型是重疾险且保费大于10000", table="policy")
```

### 第四步：在SQLite执行SQL

使用 `sql_executor` 工具在 SQLite 数据库（data/nl2sql_demo.db）上真实执行生成的SQL：

```
sql_executor(sql="SELECT * FROM policy WHERE insurance_type = '重疾险' AND premium > 10000")
```

- 仅允许单条SELECT语句，其他语句会被拒绝
- 结果最多返回50行，超出时带 truncated 标志
- phone / id_card / email 等敏感字段自动脱敏输出

### 第五步：生成查询报告

将查询结果整理为结构化报告：

```markdown
# 自然语言查询报告

## 📝 原始输入
```
{用户的自然语言输入}
```

## 🔄 转换结果
- **生成的SQL**:
```sql
{生成的SQL语句}
```
- **WHERE条件**:
```
{WHERE条件表达式}
```

## 🌳 JSON逻辑树
```json
{WHERE条件的JSON格式逻辑树}
```

## 🗄️ 执行结果
- **执行状态**: {成功/失败及消息}
- **命中行数**: {rowCount}
- **返回行数**: {实际返回行数，最多50行，超出标注已截断}
- **结果数据**(敏感字段已脱敏):
```
{columns 与 rows 的表格化展示}
```

## 📊 查询分析
- **逻辑关系**: {识别到的AND/OR}
- **查询字段**: {涉及的字段}
- **比较条件**: {比较运算符和值}

## 💡 使用建议
{对查询条件的解释和建议}
```

## 使用示例

### 简单条件查询

```
用户：查询年龄大于30的用户
步骤：nl_to_sql_converter(input="年龄大于30")
→ 生成SQL: SELECT * FROM users WHERE age > 30
→ 输出JSON逻辑树:
{
  "expression": {
    "type": "GT",
    "left": {"type": "Column", "value": "age"},
    "right": {"type": "Literal", "value": 30}
  }
}
→ 生成查询报告
```

### AND条件查询

```
用户：查找年龄大于30且城市是上海的用户
步骤：nl_to_sql_converter(input="年龄大于30且城市是上海")
→ 生成SQL: SELECT * FROM users WHERE age > 30 AND city = '上海'
→ 输出JSON逻辑树:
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
→ 生成查询报告
```

### OR条件查询

```
用户：筛选职业是工程师或者产品经理的人
步骤：nl_to_sql_converter(input="职业是工程师或者产品经理")
→ 生成SQL: SELECT * FROM users WHERE occupation = '工程师' OR occupation = '产品经理'
→ 输出JSON逻辑树:
{
  "expression": {
    "type": "Or",
    "left": {
      "type": "EQ",
      "left": {"type": "Column", "value": "occupation"},
      "right": {"type": "Literal", "value": "工程师"}
    },
    "right": {
      "type": "EQ",
      "left": {"type": "Column", "value": "occupation"},
      "right": {"type": "Literal", "value": "产品经理"}
    }
  }
}
→ 生成查询报告
```

### 复合条件查询

```
用户：查找年龄大于30且城市是上海或者状态是活跃的用户
步骤：nl_to_sql_converter(input="年龄大于30且城市是上海或者状态是活跃")
→ 生成SQL: SELECT * FROM users WHERE age > 30 AND city = '上海' OR status = '活跃'
→ 输出JSON逻辑树:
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
      "right": {"type": "Literal", "value": "活跃"}
    }
  }
}
→ 生成查询报告
```

## 查询流程

```
用户输入: "查找年龄大于30且城市是上海的用户"
    │
    ▼
┌─────────────────────────────────────────┐
│ 第一步：识别用户意图                    │
│ 关键词：查找、条件查询                  │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第二步：提取查询条件                    │
│ input="年龄大于30且城市是上海"          │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第三步：调用自然语言查询工具            │
│ nl_to_sql_converter(input="...",        │
│                     table="customer")   │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第四步：在SQLite执行SQL                 │
│ sql_executor(sql="SELECT ...")          │
│ - 仅允许单条SELECT                      │
│ - 最多返回50行，敏感字段脱敏            │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第五步：生成查询报告                    │
│ - 原始输入                              │
│ - 生成的SQL                             │
│ - WHERE条件                             │
│ - AST结构                               │
│ - 执行结果（脱敏后的数据）              │
│ - 查询分析                              │
└─────────────────────────────────────────┘
    │
    ▼
返回Markdown格式的查询报告
```

## 支持的查询语法

### 逻辑关系词
- **AND**: 且、并且、和、而且、同时
- **OR**: 或、或者、还是

### 比较运算符
- **大于**: 大于、超过、高于
- **大于等于**: 大于等于、至少、不少于
- **小于**: 小于、低于
- **小于等于**: 小于等于、至多、不超过
- **等于**: 等于、是、为
- **不等于**: 不等于、不是

### 字段名映射（按表）

**users / customer（客户表）**
- **年龄/岁数** → age
- **城市/所在城市** → city
- **职业/工作/职位** → occupation
- **性别** → gender
- **状态** → status
- **电话/手机** → phone
- **邮箱** → email
- **公司/单位** → company
- **地址** → address
- **姓名/名字** → name
- **证件号** → id_card

**policy（保单表）**
- **保单号** → policy_id
- **险种/险种类型** → insurance_type
- **保费** → premium
- **保额** → sum_insured
- **缴费年期** → payment_years
- **缴费频次** → payment_frequency
- **生效日** → start_date
- **满期日** → end_date
- **状态** → status
- **投保人** → policyholder_id
- **被保人** → insured_name
- **受益人** → beneficiary_name

**claim（理赔表）**
- **报案时间** → report_date
- **出险类型** → incident_type
- **报案金额** → report_amount
- **赔付金额** → paid_amount
- **赔付日期** → pay_date
- **状态** → status
- **保单号** → policy_id

**benefit_payment（给付表）**
- **给付类型** → benefit_type
- **给付时间** → pay_date
- **给付金额** → amount
- **领取方式** → receive_method
- **保单号** → policy_id

## 错误处理

### 无法识别的输入
如果输入无法识别，工具会返回错误信息：
```
❌ 无法识别查询条件，请提供更明确的描述
```

### 字段不存在
如果查询的字段不在用户表中：
```
❌ 查询的字段不存在
```

## 质量要求

1. **准确识别**：正确识别逻辑关系和比较运算符
2. **正确映射**：准确映射中文字段名到英文字段名
3. **SQL规范**：生成的SQL语法正确
4. **JSON逻辑树清晰**：输出的JSON逻辑树结构一致，便于递归解析
5. **错误提示**：无法识别时提供友好提示

## 数据说明

演示数据库为 SQLite（data/nl2sql_demo.db，由 MockDataGenerator 生成），包含 4 张表：

- **customer（客户表，1000行）**：id, name, id_card, age, gender, phone, email, address, occupation, company
- **policy（保单表，2023行）**：policy_id, policyholder_id, insured_name, beneficiary_name, insurance_type, premium, payment_years, payment_frequency, sum_insured, start_date, end_date, status
- **claim（理赔表）**：claim_id, policy_id, report_date, incident_type, report_amount, paid_amount, pay_date, status
- **benefit_payment（给付表）**：id, policy_id, benefit_type, pay_date, amount, receive_method

- 查询目标表通过 table 参数指定（缺省为 users），支持中文字段名映射
- 生成的SQL可通过 sql_executor 工具在 SQLite 上真实执行，返回脱敏后的结果（最多50行）
