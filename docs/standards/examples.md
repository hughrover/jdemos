# 示例项目

## 概述

本文档提供示例项目，演示如何使用 Skill 和 Tool 规范开发新功能。

## 示例 1：字符串处理工具

### 需求

创建一个字符串处理工具，支持字符串反转功能。

### 实现

#### 1. 创建 Tool

**文件**：`src/main/java/agent/demo/agent/tools/string/StringReverseTool.java`

```java
package agent.demo.agent.tools.string;

import java.util.function.Function;

/**
 * 字符串反转工具
 * 将输入的字符串反转
 */
public class StringReverseTool implements Function<StringReverseTool.Request, StringReverseTool.Response> {

    public static final String DESCRIPTION = """
            字符串反转工具。将输入的字符串反转。
            输入参数：input - 要反转的字符串
            输出结果：反转后的字符串
            """;

    @Override
    public Response apply(Request request) {
        // 参数验证
        if (request.input() == null || request.input().trim().isEmpty()) {
            return new Response(false, "输入不能为空", null);
        }

        try {
            // 执行反转
            String reversed = new StringBuilder(request.input()).reverse().toString();
            return new Response(true, "反转成功", reversed);
        } catch (Exception e) {
            return new Response(false, "反转失败: " + e.getMessage(), null);
        }
    }

    /**
     * 请求记录类
     */
    public record Request(String input) {}

    /**
     * 响应记录类
     */
    public record Response(
        boolean success,
        String message,
        String result
    ) {}
}
```

#### 2. 注册 Tool Bean

**文件**：`src/main/java/agent/demo/agent/ChatbotAgent.java`

```java
@Bean
public ToolCallback stringReverse() {
    StringReverseTool tool = new StringReverseTool();
    return FunctionToolCallback.builder("string_reverse", tool)
            .description("字符串反转工具。将输入的字符串反转。")
            .inputType(StringReverseTool.Request.class)
            .build();
}
```

#### 3. 创建 Skill

**文件**：`skills/string-reverse/SKILL.md`

```markdown
---
name: string-reverse
description: 当用户需要反转字符串时使用此技能。适用于文本处理、数据转换等场景。当用户提到反转、倒序、reverse等内容时，触发此技能。
---

# 字符串反转指南

## 概述

本技能提供字符串反转功能，将输入的字符串反转。

## 重要说明：使用字符串反转工具

**必须使用 `string_reverse` 工具进行字符串反转。**

## 操作步骤

### 第一步：识别用户意图

从用户输入中判断是否需要字符串反转功能：

**触发关键词**：
- 反转、倒序、reverse
- 字符串处理、文本处理

### 第二步：获取输入字符串

从用户输入中提取要反转的字符串。

### 第三步：调用字符串反转工具

使用 `string_reverse` 工具进行反转：

```
string_reverse(input="Hello World")
```

### 第四步：返回结果

将反转后的字符串返回给用户。

## 使用示例

### 示例 1：反转英文字符串

```
用户：反转字符串 "Hello World"
步骤：string_reverse(input="Hello World")
→ 输出：dlroW olleH
```

### 示例 2：反转中文字符串

```
用户：反转 "你好世界"
步骤：string_reverse(input="你好世界")
→ 输出：界世好你
```

## 查询流程

```
用户输入: "反转字符串 'Hello World'"
    │
    ▼
┌─────────────────────────────────────────┐
│ 第一步：识别用户意图                    │
│ 关键词：反转、字符串                    │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第二步：获取输入字符串                  │
│ input="Hello World"                     │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第三步：调用字符串反转工具              │
│ string_reverse(input="Hello World")     │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第四步：返回结果                        │
│ 输出：dlroW olleH                       │
└─────────────────────────────────────────┘
    │
    ▼
返回反转后的字符串
```

## 质量要求

1. **准确反转**：正确反转字符串
2. **支持中文**：支持中文字符反转
3. **错误提示**：输入为空时提供明确提示
4. **格式规范**：输出格式统一规范
```

#### 4. 编写单元测试

**文件**：`src/test/java/agent/demo/agent/tools/string/StringReverseToolTest.java`

```java
package agent.demo.agent.tools.string;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StringReverseToolTest {

    private StringReverseTool tool;

    @BeforeEach
    void setUp() {
        tool = new StringReverseTool();
    }

    @Test
    void test正常输入() {
        StringReverseTool.Request request = new StringReverseTool.Request("Hello");
        StringReverseTool.Response response = tool.apply(request);

        assertTrue(response.success());
        assertEquals("olleH", response.result());
    }

    @Test
    void test空输入() {
        StringReverseTool.Request request = new StringReverseTool.Request(null);
        StringReverseTool.Response response = tool.apply(request);

        assertFalse(response.success());
        assertTrue(response.message().contains("不能为空"));
    }

    @Test
    void test中文输入() {
        StringReverseTool.Request request = new StringReverseTool.Request("你好");
        StringReverseTool.Response response = tool.apply(request);

        assertTrue(response.success());
        assertEquals("好你", response.result());
    }
}
```

## 示例 2：数据查询工具

### 需求

创建一个数据查询工具，支持根据条件查询用户信息。

### 实现

#### 1. 创建 Tool

**文件**：`src/main/java/agent/demo/agent/tools/data/UserQueryTool.java`

```java
package agent.demo.agent.tools.data;

import java.util.function.Function;
import java.util.List;
import java.util.ArrayList;

/**
 * 用户查询工具
 * 根据条件查询用户信息
 */
public class UserQueryTool implements Function<UserQueryTool.Request, UserQueryTool.Response> {

    public static final String DESCRIPTION = """
            用户查询工具。根据条件查询用户信息。
            输入参数：name - 用户名（可选），age - 年龄（可选）
            输出结果：用户列表
            """;

    @Override
    public Response apply(Request request) {
        // 参数验证
        if (request.name() == null && request.age() == null) {
            return new Response(false, "至少提供一个查询条件", null);
        }

        try {
            // 执行查询
            List<User> users = queryUsers(request.name(), request.age());
            return new Response(true, "查询成功", users);
        } catch (Exception e) {
            return new Response(false, "查询失败: " + e.getMessage(), null);
        }
    }

    private List<User> queryUsers(String name, Integer age) {
        // 查询逻辑
        List<User> users = new ArrayList<>();
        // 添加模拟数据
        if (name != null && name.equals("张三")) {
            users.add(new User("张三", 30, "zhangsan@example.com"));
        }
        return users;
    }

    /**
     * 请求记录类
     */
    public record Request(String name, Integer age) {}

    /**
     * 响应记录类
     */
    public record Response(
        boolean success,
        String message,
        List<User> users
    ) {}

    /**
     * 用户记录类
     */
    public record User(String name, Integer age, String email) {}
}
```

#### 2. 注册 Tool Bean

**文件**：`src/main/java/agent/demo/agent/ChatbotAgent.java`

```java
@Bean
public ToolCallback userQuery() {
    UserQueryTool tool = new UserQueryTool();
    return FunctionToolCallback.builder("user_query", tool)
            .description("用户查询工具。根据条件查询用户信息。")
            .inputType(UserQueryTool.Request.class)
            .build();
}
```

#### 3. 创建 Skill

**文件**：`skills/user-query/SKILL.md`

```markdown
---
name: user-query
description: 当用户需要查询用户信息时使用此技能。适用于根据用户名、年龄等条件查询用户。当用户提到查询用户、查找用户、用户信息等内容时，触发此技能。
---

# 用户查询指南

## 概述

本技能提供用户信息查询功能，支持根据用户名、年龄等条件查询用户。

## 重要说明：使用用户查询工具

**必须使用 `user_query` 工具进行用户查询。**

## 操作步骤

### 第一步：识别用户意图

从用户输入中判断是否需要查询用户信息：

**触发关键词**：
- 查询用户、查找用户
- 用户信息、用户资料

### 第二步：提取查询条件

从用户输入中提取查询条件：
- **用户名**：如张三、李四
- **年龄**：如 30、25

### 第三步：调用用户查询工具

使用 `user_query` 工具进行查询：

```
user_query(name="张三", age=30)
```

### 第四步：返回结果

将查询结果返回给用户。

## 使用示例

### 示例 1：按用户名查询

```
用户：查询用户张三
步骤：user_query(name="张三", age=null)
→ 输出：找到用户张三，年龄30，邮箱zhangsan@example.com
```

### 示例 2：按年龄查询

```
用户：查找30岁的用户
步骤：user_query(name=null, age=30)
→ 输出：找到用户列表
```

## 查询流程

```
用户输入: "查询用户张三"
    │
    ▼
┌─────────────────────────────────────────┐
│ 第一步：识别用户意图                    │
│ 关键词：查询用户                        │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第二步：提取查询条件                    │
│ name="张三"                             │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第三步：调用用户查询工具                │
│ user_query(name="张三", age=null)       │
└─────────────────────────────────────────┘
    │
    ▼
┌─────────────────────────────────────────┐
│ 第四步：返回结果                        │
│ 输出：找到用户张三                      │
└─────────────────────────────────────────┘
    │
    ▼
返回查询结果
```

## 质量要求

1. **准确查询**：正确查询用户信息
2. **支持模糊查询**：支持模糊匹配
3. **错误提示**：查询失败时提供明确提示
4. **格式规范**：输出格式统一规范
```

## 总结

以上示例展示了如何使用 Skill 和 Tool 规范开发新功能：

1. **创建 Tool**：实现具体功能逻辑
2. **注册 Tool Bean**：在 ChatbotAgent 中注册
3. **创建 Skill**：定义触发条件和使用说明
4. **编写单元测试**：验证功能正确性

遵循这些规范，可以确保代码质量和一致性。
