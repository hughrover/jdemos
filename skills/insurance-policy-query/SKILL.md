---
name: insurance-policy-query
description: Use this skill when the user wants to query insurance policy information. This includes searching policies by customer name, customer ID, or policy conditions. If the user mentions looking up insurance policy, checking policy details, or querying policy information, use this skill.
---

# Insurance Policy Query Guide

## Overview

本技能以 SQLite 数据库（`data/nl2sql_demo.db`）的 `policy` 表为数据源查询保单信息：

1. 先用 `search_users` 按姓名/拼音找到客户 ID
2. 再用 `sql_executor` 动态生成并执行 SQL 查询保单

## IMPORTANT: Two-Step Query Process

**必须使用已注册的工具完成查询，不要创建任何 Python 脚本或临时文件。**

### Step 1: Get User IDs

Use the `search_users` tool to find users by name or pinyin:

```
search_users(query="陈伟")
search_users(query="chenwei")
search_users(query="cw")
```

This will return a list of matching users with their IDs.

### Step 2: Query Policies via sql_executor

Use the `sql_executor` tool to query the `policy` table by user IDs:

```
sql_executor(sql="SELECT policy_id, policyholder_id, insured_name, insurance_type, premium, sum_insured, start_date, end_date, status FROM policy WHERE policyholder_id IN (4, 5)")
```

- 仅允许单条 SELECT，结果最多 50 行，超出带 truncated 标志
- 条件过滤也可用 `nl_to_sql_converter` 生成（如"险种是教育保险且保费大于30000"）

## Usage Examples

### Query by User Name

```
User: 查看陈伟的保单
Action 1: search_users(query="陈伟")
Action 2: sql_executor(sql="SELECT * FROM policy WHERE policyholder_id = 4")
```

### Query by Pinyin / Initials

```
User: 查看chenwei的保单
Action 1: search_users(query="chenwei")
Action 2: sql_executor(sql="SELECT * FROM policy WHERE policyholder_id IN (4, 5)")
```

### Query by User ID

```
User: 查询用户1的保单
Action: sql_executor(sql="SELECT * FROM policy WHERE policyholder_id = 1")
```

### Query by Policy Conditions

```
User: 查一下保费大于30000的教育保险保单
Action 1: nl_to_sql_converter(input="险种类型是教育保险且保费大于30000", table="policy")
Action 2: sql_executor(sql="SELECT * FROM policy WHERE insurance_type = '教育保险' AND premium > 30000")
```

## Response Format

`sql_executor` 返回 success / rowCount / columns / rows / truncated。请将结果整理为表格或如下格式呈现：

```
保单号：P000001
投保人ID：1
被保险人：张三的家属
险种：教育保险
保费：49884.00元
保额：1047564.00元
保险期间：2024-06-11 至 2026-06-11
状态：有效
```

## Technical Details

### Service Architecture

```
智能体
    ↓ 调用
User Info Skill (search_users)
    ↓ 返回客户ID列表
sql_executor 工具
    ↓ JDBC 查询
SQLite policy 表（data/nl2sql_demo.db）
```

### REST API（可选）

应用内同时保留了 REST 接口（同样基于 SQLite policy 表）：

- `GET /api/insurance-policies?policyholderId={id}` - Get policies by policyholder ID
- `GET /api/insurance-policies/count` - Get total policy count

### User Info Skill

The user information query skill supports:
- Exact name matching (Chinese characters)
- Pinyin full match (e.g., "chenwei")
- Pinyin initial match (e.g., "cw")
- Fuzzy matching for similar pronunciations
