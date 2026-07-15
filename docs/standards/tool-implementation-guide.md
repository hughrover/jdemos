# Tool 实现指南

## 概述

本文档提供 Tool（工具）的详细实现指南，帮助开发者快速创建符合规范的 Tool。

## 快速开始

### 1. 创建包结构

```bash
mkdir -p src/main/java/agent/demo/agent/tools/{module}
```

### 2. 创建 Tool 类

```java
package agent.demo.agent.tools.{module};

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

### 3. 注册 Tool Bean

在 `ChatbotAgent.java` 中添加：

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

## 详细规范

### 类结构

```java
package agent.demo.agent.tools.{module};  // 包名

import java.util.function.Function;

/**
 * {功能}工具
 * {详细描述}
 */
public class {功能}Tool implements Function<{功能}Tool.Request, {功能}Tool.Response> {

    // 工具描述常量
    public static final String DESCRIPTION = """
            {工具描述}
            """;

    // 主要方法
    @Override
    public Response apply(Request request) {
        // 1. 参数验证
        if (request.input() == null) {
            return new Response(false, "参数不能为空", null);
        }

        try {
            // 2. 业务逻辑
            String result = processInput(request.input());

            // 3. 返回结果
            return new Response(true, "成功", result);
        } catch (Exception e) {
            // 4. 异常处理
            return new Response(false, "处理失败: " + e.getMessage(), null);
        }
    }

    // 私有方法
    private String processInput(String input) {
        // 处理逻辑
        return input;
    }

    // 请求记录类
    public record Request(String input) {}

    // 响应记录类
    public record Response(
        boolean success,
        String message,
        String result
    ) {}
}
```

### Record 类规范

#### 请求类

```java
/**
 * 请求记录类
 * 包含工具需要的所有输入参数
 */
public record Request(
    String param1,      // 必需参数
    Integer param2,     // 可选参数
    List<String> param3 // 复杂参数
) {}
```

#### 响应类

```java
/**
 * 响应记录类
 * 包含工具的所有输出结果
 */
public record Response(
    boolean success,    // 是否成功
    String message,     // 状态消息
    String result,      // 主要结果
    Map<String, Object> metadata  // 附加信息
) {}
```

### 错误处理

```java
@Override
public Response apply(Request request) {
    // 1. 参数验证
    if (request.input() == null || request.input().trim().isEmpty()) {
        return new Response(false, "输入参数不能为空", null);
    }

    try {
        // 2. 业务逻辑
        String result = processInput(request.input());
        return new Response(true, "处理成功", result);

    } catch (IllegalArgumentException e) {
        // 3. 参数错误
        return new Response(false, "参数错误: " + e.getMessage(), null);

    } catch (Exception e) {
        // 4. 其他异常
        return new Response(false, "处理失败: " + e.getMessage(), null);
    }
}
```

### 日志记录

```java
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MyTool implements Function<MyTool.Request, MyTool.Response> {

    private static final Logger log = LoggerFactory.getLogger(MyTool.class);

    @Override
    public Response apply(Request request) {
        log.info("开始处理请求: {}", request);

        try {
            String result = processInput(request.input());
            log.info("处理成功: {}", result);
            return new Response(true, "成功", result);
        } catch (Exception e) {
            log.error("处理失败", e);
            return new Response(false, "失败: " + e.getMessage(), null);
        }
    }
}
```

## 示例

### 示例 1：简单字符串处理工具

```java
package agent.demo.agent.tools.string;

import java.util.function.Function;

public class StringReverseTool implements Function<StringReverseTool.Request, StringReverseTool.Response> {

    public static final String DESCRIPTION = """
            字符串反转工具。将输入的字符串反转。
            """;

    @Override
    public Response apply(Request request) {
        if (request.input() == null) {
            return new Response(false, "输入不能为空", null);
        }

        String reversed = new StringBuilder(request.input()).reverse().toString();
        return new Response(true, "反转成功", reversed);
    }

    public record Request(String input) {}
    public record Response(boolean success, String message, String result) {}
}
```

### 示例 2：数据查询工具

```java
package agent.demo.agent.tools.data;

import java.util.function.Function;
import java.util.List;
import java.util.ArrayList;

public class UserQueryTool implements Function<UserQueryTool.Request, UserQueryTool.Response> {

    public static final String DESCRIPTION = """
            用户查询工具。根据条件查询用户信息。
            """;

    @Override
    public Response apply(Request request) {
        if (request.name() == null && request.age() == null) {
            return new Response(false, "至少提供一个查询条件", null);
        }

        try {
            List<User> users = queryUsers(request.name(), request.age());
            return new Response(true, "查询成功", users);
        } catch (Exception e) {
            return new Response(false, "查询失败: " + e.getMessage(), null);
        }
    }

    private List<User> queryUsers(String name, Integer age) {
        // 查询逻辑
        return new ArrayList<>();
    }

    public record Request(String name, Integer age) {}
    public record Response(boolean success, String message, List<User> users) {}
    public record User(String name, Integer age, String email) {}
}
```

### 示例 3：外部 API 调用工具

```java
package agent.demo.agent.tools.api;

import java.util.function.Function;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class ApiCallTool implements Function<ApiCallTool.Request, ApiCallTool.Response> {

    public static final String DESCRIPTION = """
            API调用工具。调用外部API获取数据。
            """;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Override
    public Response apply(Request request) {
        if (request.url() == null || request.url().trim().isEmpty()) {
            return new Response(false, "URL不能为空", null);
        }

        try {
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(java.net.URI.create(request.url()))
                    .GET()
                    .build();

            HttpResponse<String> httpResponse = httpClient.send(
                    httpRequest, HttpResponse.BodyHandlers.ofString());

            if (httpResponse.statusCode() == 200) {
                return new Response(true, "调用成功", httpResponse.body());
            } else {
                return new Response(false, "调用失败: " + httpResponse.statusCode(), null);
            }
        } catch (Exception e) {
            return new Response(false, "调用异常: " + e.getMessage(), null);
        }
    }

    public record Request(String url) {}
    public record Response(boolean success, String message, String result) {}
}
```

## 测试指南

### 单元测试模板

```java
package agent.demo.agent.tools.{module};

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class {功能}ToolTest {

    private {功能}Tool tool;

    @BeforeEach
    void setUp() {
        tool = new {功能}Tool();
    }

    @Test
    void test正常场景() {
        {功能}Tool.Request request = new {功能}Tool.Request("test");
        {功能}Tool.Response response = tool.apply(request);

        assertTrue(response.success());
        assertNotNull(response.result());
    }

    @Test
    void test空输入() {
        {功能}Tool.Request request = new {功能}Tool.Request(null);
        {功能}Tool.Response response = tool.apply(request);

        assertFalse(response.success());
        assertTrue(response.message().contains("不能为空"));
    }

    @Test
    void test异常场景() {
        // 测试异常情况
    }
}
```

## 最佳实践

1. **单一职责**：每个 Tool 只做一件事
2. **参数验证**：在 apply 方法开始时验证参数
3. **错误处理**：使用 try-catch 处理异常
4. **日志记录**：记录关键操作和异常
5. **不可变性**：使用 Record 类确保数据不可变
6. **文档注释**：为类和方法添加 JavaDoc 注释

## 常见问题

### Q: Tool 可以调用其他 Tool 吗？

A: 可以。Tool 可以通过依赖注入调用其他 Tool。

### Q: Tool 可以访问数据库吗？

A: 可以。Tool 可以通过 Service 层访问数据库。

### Q: Tool 可以有状态吗？

A: 尽量避免。Tool 应该是无状态的，便于测试和复用。
