---
name: user-info-query
description: Use this skill when the user wants to query customer information, search for customers by name, or look up a customer's insurance data. This includes searching by Chinese name, pinyin, pinyin initials, or fuzzy matching, as well as querying a customer's policies (保单), claims (理赔), and benefit payments (生存金/年金给付流水) from the SQLite database. If the user mentions looking up someone's information, finding a customer, or querying a customer's policies/claims/payments, use this skill.
---

# 客户信息查询指南

## 概述

本技能以 SQLite 数据库（`data/nl2sql_demo.db`）为数据源查询客户信息及其名下各类保险业务数据，支持：

- 按中文姓名、拼音全拼、拼音首字母、模糊发音查找客户（通过 `search_users` 工具）
- 查找客户后，动态生成 SQL 查询其保单、理赔、给付流水等关联信息（通过 `nl_to_sql_converter` + `sql_executor` 工具）
- 跨表 JOIN 查询客户全景信息（通过 `sql_executor` 直接执行）

## 数据说明

数据源为 SQLite 数据库 `data/nl2sql_demo.db`，共 4 张表：

- **customer（客户表，1000行）**：id, name, id_card, age, gender, phone, email, address, occupation, company
- **policy（保单表）**：policy_id, policyholder_id(=customer.id), insured_name, beneficiary_name, insurance_type, premium, payment_years, payment_frequency, sum_insured, start_date, end_date, status
- **claim（理赔表）**：claim_id, policy_id, report_date, incident_type, report_amount, paid_amount, pay_date, status
- **benefit_payment（给付表）**：id, policy_id, benefit_type, pay_date, amount, receive_method

关联关系：**所有业务表都挂在 policy 上（policy_id），policy 再通过 policyholder_id 挂回 customer**。任意主题最多两跳即可回到客户维度。

## 重要说明：使用已注册的工具

**必须使用以下工具完成查询，不要创建任何 Python 脚本或临时文件：**

1. `search_users` —— 查找客户（姓名/拼音/首字母/模糊）
2. `nl_to_sql_converter` —— 将中文单表查询条件转换为 SQL
3. `sql_executor` —— 在 SQLite 上执行 SELECT（支持 JOIN/聚合，敏感字段自动脱敏，最多返回 50 行）

## 查询编排

### 第一步：找客户

调用 `search_users` 定位客户，拿到客户 ID 和基本信息：

```
search_users(query="陶国军")
search_users(query="taoguojun")
search_users(query="tgj")
```

智能搜索优先级：精确姓名 → 拼音全拼 → 拼音首字母 → 模糊拼音 → 模糊姓名。

### 第二步：查关联信息（按需）

**场景 A：单表条件查询** —— 用 `nl_to_sql_converter` 生成 SQL，再交 `sql_executor` 执行：

```
用户：查一下保费大于30000的保单有哪些
nl_to_sql_converter(input="保费大于30000", table="policy")
→ SELECT * FROM policy WHERE premium > 30000
sql_executor(sql="SELECT * FROM policy WHERE premium > 30000")
```

**场景 B：查某个客户的关联信息** —— 先由第一步拿到客户 ID/姓名，再构造 SQL 交 `sql_executor` 执行：

```
用户：查询陶国军名下的所有保单
sql_executor(sql="SELECT * FROM policy WHERE policyholder_id = (SELECT id FROM customer WHERE name = '陶国军')")
```

```
用户：查询陶国军的理赔记录
sql_executor(sql="SELECT cl.* FROM claim cl JOIN policy p ON cl.policy_id = p.policy_id JOIN customer c ON p.policyholder_id = c.id WHERE c.name = '陶国军'")
```

```
用户：查询陶国军的生存金给付流水
sql_executor(sql="SELECT bp.* FROM benefit_payment bp JOIN policy p ON bp.policy_id = p.policy_id JOIN customer c ON p.policyholder_id = c.id WHERE c.name = '陶国军'")
```

**场景 C：客户全景 / 跨表统计** —— 直接构造 JOIN 或聚合 SQL 交 `sql_executor` 执行：

```
用户：陶国军一共有几张保单、累计赔付多少
sql_executor(sql="SELECT c.name, COUNT(DISTINCT p.policy_id) AS policy_count, COALESCE(SUM(cl.paid_amount), 0) AS total_paid FROM customer c LEFT JOIN policy p ON p.policyholder_id = c.id LEFT JOIN claim cl ON cl.policy_id = p.policy_id AND cl.status = '已赔付' WHERE c.name = '陶国军' GROUP BY c.name")
```

注意：`nl_to_sql_converter` 只生成单表 WHERE 条件；涉及 JOIN、GROUP BY、子查询时，直接手写 SQL 交 `sql_executor` 执行即可。

## 使用示例

### 按姓名查客户

```
用户：查询用户陶国军
步骤：search_users(query="陶国军")
→ 返回客户 ID、姓名、年龄、性别、电话、邮箱、地址、公司、职位
```

### 查客户的保单

```
用户：陶国军买了哪些保险
步骤一：search_users(query="陶国军") → 确认客户存在
步骤二：sql_executor(sql="SELECT policy_id, insurance_type, premium, sum_insured, status FROM policy WHERE policyholder_id = <客户ID>")
```

### 查客户的理赔

```
用户：陶国军理赔过多少次，都赔了什么
步骤一：search_users(query="陶国军")
步骤二：sql_executor(sql="SELECT cl.claim_id, cl.incident_type, cl.paid_amount, cl.pay_date, cl.status FROM claim cl JOIN policy p ON cl.policy_id = p.policy_id WHERE p.policyholder_id = <客户ID>")
```

## 响应格式

`search_users` 返回格式：

```
找到 1 个匹配的用户：

用户ID：123
姓名：陶国军
年龄：23
性别：男
电话：13355893226
邮箱：taoguojun1@qq.com
地址：长春市西城区街道57号
公司：美团
职位：人力资源经理
```

`sql_executor` 返回 success / rowCount / columns / rows / truncated，请将结果整理为表格呈现。

## 敏感信息说明

- `sql_executor` 对 phone / id_card / email 列**自动脱敏**输出；
- `search_users` 返回的电话、邮箱为内存明文数据，整理最终答复时请遵循最小化展示原则。

## 技术细节

### 服务架构

```
search_users 工具链路：
UserInfoTool (ToolCallback)
    ↓
UserInfoService (拼音/模糊智能搜索，pinyin4j 实时转换)
    ↓
CustomerDataCache (内存索引)
    ↓
CustomerDataLoader → SQLite customer 表（data/nl2sql_demo.db）

关联查询链路：
nl_to_sql_converter (单表条件 → SQL + AST)
    ↓
sql_executor (JSqlParser 安全校验 → JDBC 执行 → 脱敏输出)
```

### 性能

- 客户数据缓存在内存中，拼音实时转换，展示结果限 20 条
- SQL 执行结果限 50 行，超出带 truncated 标志
