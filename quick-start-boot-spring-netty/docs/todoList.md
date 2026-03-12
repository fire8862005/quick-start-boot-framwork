# quick-start-boot-spring-netty 重构待办清单

- 已将 `ProtocolDetectionRegistryCenter` 拆分为 `ProtocolDetectionRegistry` / `ProtocolDetectionRegistrar`，保留兼容门面，并补齐协议检测策略注册顺序测试。
- 已将协议配置装配从 `ProtocolConfiguratorFactory` 中剥离，新增 `ProtocolConfiguratorRegistrar` 在 Bean 注册期统一归档 `ProtocolPipelineConfigurator`。
- 已将 `MessageMapperContainer` 收敛为兼容门面，新增 `ProtobufMessageMapperRegistry` / `ProtobufMessageMapperRegistrar` 统一管理协议映射器。
> 目标：按“框架归框架、业务归业务、接入友好、统一协议接入能力”的方向，对 `quick-start-boot-spring-netty` 做非兼容式解耦重构。
>
> 原则：
> - 不以兼容旧实现为优先
> - 优先收缩框架边界，避免继续堆叠能力
> - 框架只保留通用基础设施，业务全部外移
> - 每一阶段完成后都要补最小可运行验证

## 当前进展（2026-03-12）

- 已新增模式化上下文测试，固化最小 / 标准 / 扩展三类接入模式的 Bean 组合，并验证消息处理器、协议配置器、出站拦截器、Protobuf 映射器扩展点可被自动发现。
- 已同步 `需求分析.md`：对齐 starter 接入模式、扩展点、运行时主链路、连接组合服务、Sample HTTP API 与运维扩展规则，避免文档继续引用旧实现。
- 已补齐指标扩展点验证：`MetricsConfiguration` 现支持业务侧覆盖 `MeterRegistry`，并通过自动化测试固化默认注册表与自定义注册表的装配边界。
- 已补齐健康检查扩展点验证：`NettyHealthConfiguration` 现通过自动化测试固化默认健康指示器、业务侧同名覆盖以及总开关 / 分项开关的装配边界。
- 已补齐 starter 聚合入口装配：`NettyAutoConfiguration` 现显式提供协议注册表 / 探测注册表 / 组合探测策略 / 协议工厂等基础设施 Bean，并通过自动化测试固化最小 / 标准 / 扩展三类接入模式在 starter 入口的真实装配边界。
- 已补齐正式支持协议最小示例测试：在 starter 层通过自动化测试验证 `string-v1`、`json-v1`、`protobuf`、`binary`、`http` 五种正式支持协议的最小配置均可独立启动。
- 已补齐 starter 扩展点最小示例测试：在聚合入口通过自动化测试验证消息处理器、Protobuf 映射器、出站拦截器以及监控/健康扩展点都可按最小方式接入。
- 已直接下线内置负载均衡：删除相关配置模型、自动装配与实现代码，不再保留框架内置选点/节点管理/健康检查逻辑。
- 已确认源码主路径中不再残留负载均衡代码引用；README 相关口径延后到最终统一重构时处理。
- 已移除负载均衡中未实现的 `CONSISTENT_HASH` / `RESPONSE_TIME` 策略枚举，收紧为与当前实现一致的 4 种策略。
- 已将 `http` 明确收口为管理 / 探活协议：健康检查外的 HTTP 请求返回管理型兜底响应，不再默认承载统一业务消息。
- 已在 `ProtocolNames` 中区分“正式支持协议 / 预留协议”，并在静态协议装配时对预留协议给出明确失败提示。
- 已输出按“核心 / 进阶 / 扩展”分层的配置基线，并同步清理需求分析中的旧配置说明，README 延后统一重构。
- 已清理 `NettyProperties` 中第一批无效/重复配置：移除未接入运行时的 `outbound`、`server.connectTimeout`、6 个未落地 Jackson 预留项，以及未生效的 `connection.idPrefix` / `enableStatistics` / `statisticsInterval`。
- 已从主自动装配中移除负载均衡导入，负载均衡不再进入核心默认链路。
- 已将协议探测改为显式开关，默认关闭；未开启时直接走静态协议装配。
- 已把 `selector.strategy` 从运行时配置模型中移除，并同步调整示例配置。
- 已清理 Sample 默认配置中的 `netty.load-balancer.*`，并改为 `json-v1` 单协议启动基线。
- 已完成连接层首批职责拆分：提取 `LocalChannelRegistry` 与 `ConnectionDirectory`，现有 `DistributedConnectionManager` 改为组合式实现。
- 已补齐连接别名绑定层：新增 `ConnectionAliasRegistry`，并将用户名 / sessionId / clientId 与真实连接ID解耦。
- 已修正 Sample 登录成功响应 `sessionId` 不一致问题，并在心跳处理时显式绑定 `clientId`。
- 已提炼 `CrossNodeMessageRouter` 抽象，Redis 连接管理器已改为委托路由器处理远端单播 / 广播；当前默认实现为 no-op。
- 已新增 `ConnectionRegistrationService` / `ConnectionMessagingService` 组合层，框架内部上层已改为直接依赖组合服务；`DistributedConnectionManager` 退化为兼容门面。
- 已完成协议级异常响应收口：`GlobalExceptionHandler` 不再输出裸 JSON，而是按 `http` / `json-v1` / `string-v1` / `protobuf` / `binary` 返回合法错误报文，并补齐最小自动化测试。
- 已收紧出站 handler 自动装配：`netty.outbound.*` 与条件装配口径统一，`OutboundMessageInterceptorHandler` 仅在存在拦截器 Bean 时才创建；`connection.idPrefix` 作为已下线无效配置项正式结案。
- 已移除占位 `BusinessMessageHandler`，字符串 / JSON 协议统一直接进入 `MessageDispatcherHandler`；同时将业务分发入口显式挂载到 `businessGroup`，避免继续占用 I/O 线程。
- 已修正 `AbstractProtobufMessageMapper` 泛型解析错误，补齐 `Heartbeat` 的 Protobuf 映射，并明确 `MessageEnvelope` 仅承担传输层 envelope、业务提升由 `ProtobufMessageMapper` 负责。
- 已修正 Sample 直连发送接口语义冲突，两个 Java 客户端已统一按 `json-v1` 协议收发消息，示例登录账号也与服务端内置凭据对齐。
- 已将 `RequestValidationInterceptor` 与主登录链统一到 `LoginMessage`，删除冗余 `LoginRequest` 示例模型。
- [x] 已收紧协议相关自动装配：静态单协议模式下仅注册当前协议所需的配置器、编解码器与 Trace/Protobuf 支撑 Bean；显式开启 selector 后才一次性装配全套协议组件。
- [x] 已补充线程模型说明与最小突发并发验证：新增 `MessageDispatcherThreadModelTest`，验证前置入站处理仍在 I/O 线程推进、统一业务分发入口在 `businessGroup` 线程执行。
- [x] 已将示例别名语义下沉到 Sample：框架连接别名改为通用“命名空间 + 别名”模型，不再内置 `username/clientId/sessionId`；Sample 自定义 `SampleConnectionAliasNamespaces` 承担登录、聊天、心跳会话语义。
- [x] 已下线 `MessageProcessorRegistryCenter` / `ProtocolDetectionRegistryCenter` / `MessageMapperContainer` 等兼容门面，starter 主入口统一装配真实注册中心与注册器。
- [x] 已下线 `DistributedConnectionManager` 及其本地 / Redis 兼容实现，连接层只保留组合式注册、投递、目录、别名与跨节点路由能力。
- [x] 已收紧 starter 自动装配与 sample 组件扫描边界：`DefaultNettyMessageService` 改由自动配置提供，sample 不再扫描整个 `org.dw.netty`。
- [x] 已完成 `NettyProperties` 第二轮清理：删除未生效的日志细分、指标细分、Prometheus 子配置和 TLS `keyAlias`，并删除未使用占位类 `DummyChannelHandler`。
- [x] 已将 Sample 在线会话、用户名别名绑定与统一查询入口全部收口到 `SampleSessionService`，彻底下线重复的 `UserService` 门面。
- [x] 已将 Sample 对框架 API 的消息投递入口统一收口到 `SampleSessionService`：按用户名、`clientId`、广播三类发送路径共用一套基础能力。
- [x] 已把 `ChatService` 收缩为纯聊天语义服务，只保留在线校验、私聊和群聊分发，不再直接承载通用消息发送职责。
- [x] 已将 `SampleFacadeService` 进一步拆分为 `SampleQueryService` / `SampleCommandService`，控制层查询与命令编排分离，不再依赖单一大门面。
- [x] 已将示例账号认证与客户端状态彻底拆分为 `SampleAccountService` / `SampleClientStateService`；账号认证、客户端状态、在线会话三类业务模型已独立演进。
- [x] 已继续清理 Sample 误导性命名与死代码：`SampleConfig` 重命名为 `SampleWebMvcConfig`，删除无效占位类与重复兼容门面，相关注释同步收口到真实职责。
- [x] 已收紧 Sample HTTP 命令接口成功语义：私聊目标离线、强制下线目标不在线时返回明确失败，并补齐命令服务与控制层异常测试。
- [x] 已对齐 Sample HTTP 命令侧与 Netty 入站聊天规则：私聊 / 广播均要求发送者在线，并补齐控制层异常场景与 HTTP 冒烟验证。
- [x] 已继续收缩 ChatService 职责：在线状态查询与只读汇总统一下沉到 SampleSessionService，聊天服务仅保留消息投递语义。
- [x] 已将 Sample 示例模块命名收口为聊天场景：Maven 构件名与运行时应用名调整为 `netty-sample-chat`，目录暂保留 `sample/` 以避免当前阶段路径大范围漂移。
- [ ] README / `需求分析.md` 暂未跟随本轮代码继续同步，待代码重构收尾后统一整理。

## 二、边界收缩

### 2.1 移除不属于核心定位的能力

- [x] 从核心主链路移除内置负载均衡模块
- [x] 从默认配置中移除 `netty.load-balancer.*`
- [x] 将负载均衡能力改为独立扩展模块，或直接暂时下线
- [x] 清理与负载均衡相关的自动装配、需求文档、示例配置（README 延后统一重构）

### 2.2 收缩协议能力范围

- [x] 将未实现协议统一标记为预留协议
- [x] 从需求文档 / 默认说明中移除未落地协议的“正式支持”表述（README 延后统一重构）
- [x] 仅保留当前真实闭环的协议：`http`、`string-v1`、`json-v1`、`protobuf`、`binary`
- [x] 明确 `http` 属于管理/探活类协议，不强行进入统一业务消息模型

### 2.3 精简配置项

- [x] 梳理所有 `NettyProperties` 配置项，按“核心 / 进阶 / 扩展”分层
- [x] 删除无效配置项，如未被运行时使用的配置
- [x] 删除命名不一致、语义重复或无法生效的配置项
- [x] 输出一版精简后的配置清单，作为后续实现基线

## 三、框架层重新分层

### 3.1 传输层重构

- [x] 提炼独立的传输层职责：连接生命周期、基础日志、空闲检测、TLS、流控
- [x] 明确传输层只处理 `Channel`、`ByteBuf`、连接事件
- [x] 将与业务无关的 Netty handler 统一归类到传输层

### 3.2 协议层重构

- [x] 定义协议层标准抽象：协议识别、协议编解码、协议错误响应、协议映射
- [x] 拆分“协议帧”和“业务消息”两个概念，避免混用
- [x] 引入协议级错误响应构建器
- [x] 明确哪些协议输出 `Message`，哪些协议保留原生响应对象
- [x] 将动态协议探测能力改为独立扩展开关，默认关闭

### 3.3 业务消息层重构

- [x] 保留 `Message` 作为统一业务消息抽象
- [x] 明确 `Message` 只表示业务消息，不表示底层网络帧
- [x] 保留 `CommandProcessor` / `RequestProcessor` 两类处理模型
- [x] 重写消息注册中心，使职责更单一、命名更清晰
- [x] 统一消息类型注册和冲突检测策略

### 3.4 连接层重构

- [x] 废弃当前一体化 `DistributedConnectionManager` 设计
- [x] 拆分本地连接注册：`LocalChannelRegistry`
- [x] 拆分别名绑定：用户名 / clientId / sessionId 与连接映射
- [x] 拆分连接目录：`ConnectionDirectory`
- [x] 拆分跨节点路由：`CrossNodeMessageRouter`
- [x] 由上层应用服务组合这些能力，而不是继续耦合在一个接口内

## 四、核心实现修正

### 4.1 协议与异常处理修正

- [x] 修正 `GlobalExceptionHandler` 直接输出裸 JSON 的问题
- [x] 按协议分别返回合法错误响应
- [x] 补齐各协议的异常测试样例

### 4.2 配置与自动装配修正

- [x] 修正出站配置项命名与自动装配条件不一致的问题
- [x] 修正 `connection.idPrefix` 配置未生效的问题
- [x] 清理未真正参与决策的 `selector.strategy`
- [x] 保证自动装配只装载真实需要的组件

### 4.3 线程模型修正

- [x] 明确业务 handler 是否需要卸载到业务线程池
- [x] 若需要，则显式通过 `businessGroup` 挂载业务 handler
- [x] 补充线程模型说明，并以最小突发并发自动化测试验证业务分发已卸载到 `businessGroup`

### 4.4 Protobuf 支撑修正

- [x] 修正 `AbstractProtobufMessageMapper` 泛型解析错误
- [x] 补齐 `Heartbeat` 的 Protobuf 映射或删除无用 proto 定义
- [x] 明确 Protobuf envelope 与业务消息映射边界

## 五、示例工程重构

### 5.1 Sample 与框架解耦

- [x] 把 Sample 中所有业务规则明确下沉为“示例业务”，不再混入框架能力判断
- [x] 将 Sample 的登录、聊天、心跳、用户状态管理视为业务示例，而非框架默认模型
- [x] 将 Sample 示例模块命名收口为聊天场景：构件与运行时命名使用 `netty-sample-chat`，目录暂保持 `sample/`

### 5.2 Sample 代码问题修正

- [x] 修正 `SampleController.sendMessage()` 的发送者 / 目标用户语义冲突
- [x] 修正客户端与服务端协议不一致问题
- [x] 修正示例账号与认证数据不一致问题
- [x] 修正登录成功响应中 `sessionId` 与真实会话不一致问题
- [x] 修正心跳回包依赖 `clientId` 但默认未绑定的问题
- [x] 统一 `LoginMessage` / `LoginRequest` 的角色，避免双模型并存
- [x] 统一 Sample 在线会话入口，删除重复 `UserService` 门面
- [x] 统一 Sample 消息投递入口，按用户名 / `clientId` / 广播复用 `SampleSessionService`
- [x] 将 HTTP 控制层编排拆分为查询 / 命令服务，减少单一大门面耦合
- [x] 收紧 Sample HTTP 命令接口成功语义，避免私聊发送 / 强制下线在目标离线时仍返回成功
- [x] 对齐 Sample HTTP 命令侧与 Netty 入站聊天规则：私聊 / 广播均要求发送者在线
- [x] 进一步收缩 ChatService，只保留私聊发送 / 广播语义，在线状态查询统一收口到 SampleSessionService

## 六、接入体验优化

### 6.1 框架接入方式

- [x] 输出“最小接入模式”：只配置端口、协议、一个消息处理器即可启动
- [x] 输出“标准接入模式”：带监控、健康检查、连接映射、消息扫描
- [x] 输出“扩展接入模式”：启用 Protobuf、动态协议探测、跨节点路由等

### 6.2 扩展点设计

- [x] 明确协议扩展点
- [x] 明确消息处理器扩展点
- [x] 明确消息映射器扩展点
- [x] 明确出站拦截器扩展点
- [x] 明确运维与监控扩展点

### 6.3 文档与示例同步

- [ ] 将最终接入方式、配置说明、扩展点说明同步回模块文档
- [x] 为每种正式支持协议提供最小示例
- [x] 为每个扩展点提供一个最小示例

## 七、验证与收尾

### 7.1 测试

- [x] 为单协议主链路补充最小自动化测试
- [x] 为消息分发、请求响应、连接管理补充测试
- [x] 为协议异常响应补充测试
- [x] 为 Protobuf 映射补充测试
- [x] 为 Sample 最小链路补充冒烟测试

### 7.2 文档收尾

- [ ] 确保 `需求分析.md` 与 `todoList.md` 一致
- [ ] 确保 README 中只描述真实支持能力
- [ ] 确保所有“预留能力”都被明确标识，不再混作已完成能力

## 八、推荐执行顺序

- [x] 第 1 步：先移除负载均衡与无效配置，收缩主路径
- [x] 第 2 步：重构连接层，拆分一体化连接管理
- [x] 第 3 步：重构协议层，明确协议边界与错误响应
- [x] 第 4 步：重构消息层，稳定统一业务消息模型
- [x] 第 5 步：重构 Sample，使其完全业务化、示例化
- [ ] 第 6 步：补测试、补文档、形成最终接入规范

---

后续重构默认以本清单为执行基准；如发生方向调整，优先更新本文件，再开始改代码。
