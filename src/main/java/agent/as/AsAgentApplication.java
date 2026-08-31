/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package agent.as;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.core.env.Environment;

/**
 * AgentScope 版「小蓝」智能体启动类。
 *
 * <p>与 agent.saa（Spring AI Alibaba 实现）平行，基于 AgentScope Java 2.x 的 HarnessAgent，
 * 复用 agent.common 下的工具与服务，并共享项目根目录 skills/ 下的 SKILL.md。
 * 测试界面由 agentscope-agui-spring-boot-starter 提供（AG-UI 协议，SSE 流式）。
 *
 * <p>启动方式：mvn spring-boot:run -Dspring-boot.run.main-class=agent.as.AsAgentApplication
 */
// 排除 SAA Studio（ChatUI）的自动装配：它依赖 agent.saa 侧的 AgentLoader Bean，agent.as 不需要
@SpringBootApplication(excludeName = "com.alibaba.cloud.ai.agent.studio.SaaStudioWebModuleAutoConfiguration")
@ComponentScan(basePackages = {"agent.as", "agent.common"})
public class AsAgentApplication {

	public static void main(String[] args) {
		SpringApplication.run(AsAgentApplication.class, args);
	}

	@Bean
	public ApplicationListener<ApplicationReadyEvent> asApplicationReadyListener(Environment environment) {
		return event -> {
			String port = environment.getProperty("server.port", "8080");
			String contextPath = environment.getProperty("server.servlet.context-path", "");
			System.out.println("\n🎉========================================🎉");
			System.out.println("✅ AgentScope Application is ready!");
			System.out.println("🚀 Chat with your agent: http://localhost:" + port + contextPath + "/as/index.html");
			System.out.println("🔗 AG-UI endpoint: POST http://localhost:" + port + contextPath + "/agui/run");
			System.out.println("🎉========================================🎉\n");
		};
	}
}
