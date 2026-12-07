---
title: 项目约束与工程规范（参考资料）
linkTitle: 项目约束与规范
description: quick-start-boot-framwork 官方参考资料：统一五大 Maven 依赖分层约束、文档维护边界与提交前 Java 自动格式化门禁。
weight: 20
icon: fa-solid fa-shield-halved
tags: [项目约束, 参考资料, Maven, 依赖规范, 格式化]
categories: [系统架构]
---

> [!IMPORTANT] 项目参考资料与权威约束声明
> 本页及本知识库站点（`site/`）是 `quick-start-boot-framwork` 的**唯一官方参考资料与架构约束基准**。新增模块、调整 Maven 依赖、划定包边界或提交代码前，请以此处约束为准（`AGENTS.md` 与根 `README.md` 均已指向本站）。

## 五大依赖分层约束 {#five-rules}

```infographic {height="380px"}
infographic list-grid-compact-card
data
  title 仓库统一依赖分层规范
  desc 每个模块只承担明确边界内的依赖，避免隐式传递污染
  items
    - label 1. boot-parent 只管版本与编译
      desc dependencyManagement 仅约束版本，不等于自动引入依赖
    - label 2. core 收口非 Web 通用能力
      desc 兜住 lombok 与核心契约，严禁依赖 Servlet / MVC / Validation
    - label 3. 配置处理器谁定义谁声明
      desc 定义 @ConfigurationProperties 的模块自己声明 configuration-processor
    - label 4. Codegen 注解与处理器隔离
      desc 注解 API 作为普通依赖，Processor 仅放进 annotationProcessorPaths
    - label 5. JSON 入口统一走 starter
      desc 业务依赖 json-starter，纯契约用 json-api，禁止私自 new ObjectMapper
```

### 规则 1：`boot-parent` 只负责版本与编译基线 {#rule-parent}

- `boot-parent` 负责统一依赖版本（`<dependencyManagement>`）、`maven-compiler-plugin`、通用插件默认配置与 JDK 17 基线。
- 父 POM 的版本约束**不会**把依赖自动加到子模块 classpath，子模块是否拥有某依赖仍取决于自身或上游模块的显式 `<dependencies>` 声明。

### 规则 2：`quick-start-boot-core` 坚决拆除 Web 边界 {#rule-core}

- `lombok` 等跨模块通用依赖由 `boot-parent` 定版本、`quick-start-boot-core` 显式声明，依赖了 `core` 的模块无需重复声明 `lombok`。
- **关键边界**：“通用”不包含任何特定传输协议。`core` 不再依赖 Spring Web、Servlet、Tomcat 和 Bean Validation API；原 HTTP 注解扫描工具 `AnnotationHelper`、`AnnotationScanner` 已迁至 `quick.start.boot.web.utils`。

### 规则 3：`spring-boot-configuration-processor` 谁定义谁声明 {#rule-config-processor}

- 只有自己定义了 `@ConfigurationProperties` 的模块，才在自身 `pom.xml` 中显式声明 `spring-boot-configuration-processor`。
- 禁止把配置元数据处理器塞进 `quick-start-boot-core`，避免编译期元数据依赖污染纯业务或纯 API 模块。

### 规则 4：编译期代码生成按“注解 API + 处理器”严格分层 {#rule-codegen}

```mermaid
flowchart LR
    BIZ["业务模块<br/>(标注 @AutoConvert / @EntityRef)"]
    API["quick-start-boot-codegen-annotations<br/>普通 compile 依赖"]
    PROC["quick-start-boot-codegen-processor<br/>仅 annotationProcessorPaths"]
    GEN["target/generated-sources<br/>生成 Mapper / Ref / Extractor"]

    BIZ -- "<dependencies>" --> API
    BIZ -. "maven-compiler-plugin" .-> PROC
    PROC --> GEN
```

- **绝不**把 `quick-start-boot-codegen-processor` 放进 `core` 或父 POM 的全局注解处理器链路。
- 使用 `@AutoConvert` 或 `@DeepCloneConvert` 的模块还需显式声明 `org.mapstruct:mapstruct` 作为普通编译依赖。

### 规则 5：JSON 统一依赖路径（禁止绕开 `json-starter`） {#rule-json}

| 使用方角色 | 规定引入的坐标 | 说明 |
| --- | --- | --- |
| 业务应用 / 业务 Starter / 自动装配模块 | `quick-start-boot-json-starter` | 一次性拿到 `JsonOperations`、统一 `ObjectMapper` 与自动装配 |
| 纯接口契约模块（如 `reliable-message-core`、`netty-api`） | `quick-start-boot-json-api` | 只暴露契约接口与异常，不绑定运行时实现 |
| 底层实现或单测需要 `DefaultJsonOperations` | `quick-start-boot-json-core` | 仅限实现层或测试层按需引入 |
| 纯 Jackson 注解/序列化器 SPI 扩展（如 `masking-jackson`） | 直接依赖 Jackson 基础库 | 仅提供扩展组件，不承担统一 JSON 运行时职责 |
{.wide}

## 仓库文档维护约束 {#doc-governance}

- **只在 `site/` 维护文档与架构图**：不向业务子模块内新增零散 `README.md`，根 `README.md` 仅作为指向本站点的极简入口。
- **单模块文档归位**：每个独立模块的架构图、坐标、样例与约束只在 `/architecture/modules/<name>/` 维护一份，跨层说明与重点讲解通过链接复用，避免多处复制产生漂移。

## 提交前 Java 自动格式化门禁 {#java-format}

仓库统一使用 **Spring Java Format 0.0.41**，通过根目录 `.springjavaformatconfig` 固定为 Spring Java Format 11 基线与 4 空格缩进（项目编译版本仍为 JDK 17）。

1. ### 首次克隆后启用项目级 Git Hook

   在仓库根目录执行一次即可，支持 PowerShell、CMD、Bash、Zsh 与 IDEA Terminal：

   ```bash {title="启用 pre-commit hook"}
   git config --local core.hooksPath .githooks
   git config --local --get core.hooksPath
   ```

   预期输出为 `.githooks`。

1. ### 理解暂存区隔离机制

   Hook 只格式化 `git add` 进暂存区的 Java 版本并写回 commit，**不会误提交工作区中未暂存的代码**。若同一文件既有已暂存修改又有未暂存修改，Hook 会在临时目录分别格式化并通过三方合并保留工作区改动。

1. ### 手动格式化与 CI 验收门禁

   ```bash {tab="全量自动格式化" group="fmt" value="apply"}
   mvn -DskipTests spring-javaformat:apply
   ```

   ```bash {tab="仅检查不改写" value="validate"}
   mvn -DskipTests spring-javaformat:validate
   ```

   ```bash {tab="完整构建与格式验收" value="verify"}
   mvn verify
   ```
{.steps}

> [!WARNING] 构建命令的差异
> `mvn compile` 和 `mvn test` 不会自动校验或修改代码格式；标准格式门禁绑定在 `verify` 阶段，`mvn verify` 发现格式违规会直接失败且不修改源码。
