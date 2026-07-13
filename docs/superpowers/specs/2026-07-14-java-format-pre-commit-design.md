# Java 提交前自动格式化设计

## 背景

当前项目的父 POM 已在 `pluginManagement` 中管理
`io.spring.javaformat:spring-javaformat-maven-plugin:0.0.41`，并配置 4 空格缩进和 120 字符行宽，
但本项目根 `pom.xml` 尚未在 `build.plugins` 中启用该插件，因此格式化功能目前不会执行。

仓库当前也没有项目级 Git hook。开发机器上的全局 `core.hooksPath` 属于个人环境配置，不能作为仓库协作能力。

## 目标

- 提交包含已暂存 Java 文件的 commit 时，自动使用 Spring Java Format 格式化这些文件。
- 将格式化结果自动加入当前 commit，无需开发者再次执行 `git add`。
- 不格式化、不暂存本次 commit 之外的 Java 文件。
- 防止同一 Java 文件的未暂存修改被自动加入 commit。
- 格式化失败时阻止 commit，避免提交格式不一致的代码。

## 非目标

- 不支持同一 Java 文件的部分暂存场景自动提交。
- 不自动格式化未暂存或未跟踪的 Java 文件。
- 不引入新的格式化规则，沿用父 POM 已管理的 Spring Java Format 配置。
- 不通过 watcher 或 IDE 配置强制格式化。

## 方案

### Maven 插件

在根 `pom.xml` 的 `build.plugins` 中声明 `spring-javaformat-maven-plugin`，复用父 POM 管理的版本和默认配置。
项目不重复声明插件版本、缩进和行宽，避免父子 POM 配置漂移。

插件提供手动格式化入口：

```bash
mvn spring-javaformat:apply
```

提交钩子通过 `spring-javaformat.includes` 将格式化范围限制到提交开始时已经暂存的 Java 文件。

### Git hook

仓库新增 `.githooks/pre-commit`，执行流程如下：

1. 获取暂存区中新增、复制、修改或重命名的 `.java` 文件。
2. 如果没有已暂存 Java 文件，直接放行 commit。
3. 检查这些文件在工作区是否还有未暂存修改。
4. 如果任一文件同时存在已暂存和未暂存修改，输出文件列表并中止 commit。
5. 调用 Maven 插件，只格式化第 1 步记录的 Java 文件。
6. Maven 执行成功后，仅对第 1 步记录的文件重新执行 `git add`。
7. hook 成功退出，Git 使用更新后的暂存区继续创建 commit。

第 3、4 步是安全门禁。格式化工具操作工作区中的完整文件，如果文件还含有未暂存修改，重新执行
`git add` 会把这些修改一并放入暂存区。此时中止提交能够保持开发者原本的提交边界。

### Hook 启用方式

Git 不会因为仓库中存在 `.githooks` 就自动启用它。实现中增加一次性安装入口，将当前仓库配置为：

```bash
git config core.hooksPath .githooks
```

同时在根 `README.md` 中说明首次克隆后的启用方式、手动格式化命令及部分暂存限制。

本次实施会为当前工作副本设置仓库级 `core.hooksPath`，使功能在当前环境立即生效；其他开发者仍需执行一次安装命令。

## 异常处理

- Maven 不可用、插件下载失败、POM 错误或格式化过程异常时，hook 返回非零状态并中止 commit。
- 部分暂存冲突时，hook 不修改暂存区，并提示开发者整理文件后重新提交。
- 格式化成功后只重新暂存原始 Java 文件列表，不扩大 commit 文件范围。
- hook 输出使用简洁的中文提示，命令、路径和 Maven 错误保持原始内容。

## 验证方案

实施后至少验证以下场景：

1. 没有暂存 Java 文件时，hook 成功退出且不调用格式化。
2. 暂存一个格式不规范的 Java 文件时，文件被格式化，格式化结果进入暂存区。
3. 存在其他未暂存 Java 文件时，该文件不被格式化、不被暂存。
4. 已暂存 Java 文件同时包含未暂存修改时，commit 被阻止且未暂存内容不进入暂存区。
5. 模拟 Maven 格式化失败时，commit 被阻止。
6. 执行 Maven 插件的检查或格式化命令，确认根 POM 配置能够覆盖多模块 Java 源码。
7. 对本次变更文件执行 UTF-8 编码门禁和连续问号检查。

## 交付范围

预计修改以下内容：

- 根 `pom.xml`：启用 `spring-javaformat-maven-plugin`。
- `.githooks/pre-commit`：提交前格式化与安全门禁。
- Hook 安装入口：配置仓库级 `core.hooksPath`。
- 根 `README.md`：补充启用方式、使用方法和限制说明。
