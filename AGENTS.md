# 仓库协作规则

中文文件编辑与交付使用全局 `cn-repo-guardrails`；本仓库不使用编码 watcher。

## 模块与文档约定（唯一文档源）

- **只在 `site/` 知识库维护项目文档与架构参考资料**：禁止在业务子模块内新增零散 `README.md` 或在根 `README.md` 重复堆砌长文；根 `README.md` 仅保留项目入口与站点链接。
- 模块迁移或包重组时，检查并处理影响构建、导入或工具发现的失效路径；正常 `target` 构建产物和不影响使用的空目录不要求例行清理。
- 聚合模块内部优先使用短目录名，避免出现过深、重复的物理路径；对外 `artifactId`、依赖坐标和公开文档仍应保持完整、明确的语义。
- 面向使用方的接入文档（位于 `site/content/quickstart/`）默认按“最小可运行示例 → 示例逐段解释 → 常用属性说明 → 进阶场景”组织，目标是让首次接入者不翻源码也能完成接入。

## 项目约束参考资料与验证

- 本项目的架构分层、模块边界、Maven 依赖分层与代码格式约束，统一以知识库参考资料 [`site/content/architecture/dependency-governance.md`](site/content/architecture/dependency-governance.md) 为准。
- 调整 Maven 依赖、模块边界或注解处理器时，先对照参考资料中的「五大依赖分层约束」；各独立模块约束与入口见 [`site/content/architecture/modules/`](site/content/architecture/modules/)。
- 提交或处理 Java 格式问题时，对照参考资料中的「提交前 Java 自动格式化」；保留现有 `.githooks` 对暂存内容与未暂存改动的隔离。
- 日常修改运行受影响模块的相关检查；完整构建与格式验收使用 `mvn verify`，不为纯文档修改例行运行完整构建。
- 交付时明确尚未验证或未解决的具体事项，不把恢复可运行表述为风险已消除。
