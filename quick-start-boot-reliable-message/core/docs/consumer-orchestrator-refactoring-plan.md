# ConsumerRuntimeOrchestrator 重构计划

> 状态：实施完成，代码门禁通过；Testcontainers 集成风险未闭环
> 范围：`quick-start-boot-reliable-message/core` 消费侧运行时
> 基线：`ConsumerRuntimeOrchestrator.java` 共 2075 行，当前测试文件包含 46 个 `@Test` 用例（`ConsumerRuntimeOrchestratorTest`，2100+ 行）

## 1. 问题陈述

`ConsumerRuntimeOrchestrator` 是消费链路的单点编排类，当前混合了六类职责：

| 职责 | 位置（当前行号） | 估算行数 |
| --- | --- | --- |
| 生命周期管理（start/stop/pause/resume/快照） | 153–260 | ~120 |
| 批次派发与连续区间 ack 协调 | 262–355, 1152–1543 | ~750 |
| 单条消息处理（claim 抢占/租约守卫/失败决策接线/停车） | 356–512, 778–997 | ~450 |
| 应用侧重试调度（到期扫描/执行/耗尽停车） | 578–777 | ~250 |
| offset 与提交账本持久化 | 1000–1051 | ~80 |
| 日志字段拼装与工具方法 | 其余散布 | ~150 |
| 公共数据类型（内部类/record/enum，共 19 个） | 1545–2075 | ~530 |

伴随的成本：

- 修改任何一个子问题（如 retry 策略）需要先理解整个 2000+ 行文件。
- 内部类直接闭包外部类字段（`runtimeStatesByListenerId`、`inFlightTasks`、`partitionCommitGate`），依赖关系隐式。
- 首次消费与 retry 的租约守卫结构逐行相同，是复制粘贴后平行演化的高风险点。
- 消费存储聚合接口近 40 个方法混居六个角色，能力边界只能靠读实现推断。

## 2. 目标与非目标

### 目标

1. `ConsumerRuntimeOrchestrator` 收敛为门面；行数只作为观察指标，不作为单独的完成条件。
2. 每个 extracted 组件单一职责、可独立单测。
3. 首次消费与 retry 的租约守卫合并为一处实现。
4. 消费存储按角色拆分为窄接口，能力依赖显式化。
5. 保持消费语义、状态迁移和 ack 规则不变；允许直接修改所有受影响模块的调用方和测试，不保留旧 API 兼容层。

### 非目标（明确不做）

- **不引入内存态 State 模式重写 claim 状态机。** claim 的状态迁移权威在 store 层的 CAS 条件更新（`markConsumerMessageConsumed(id, owner)` 等），orchestrator 只是调度者。在内存里再造 State 对象会把崩溃恢复不变式（`handoffConsumerMessageToRetry` 的三步原子交接、停车两步写入的回滚语义）稀释进模式封装里。
- **不动 `ConsumerFailureDecisionEngine` / `ConsumerFailurePolicy`。** 失败策略已是策略模式，无重构收益。
- **不改 store 数据模型与 Mongo 文档结构。** 本次只重组 Java 侧接口与调用结构。
- **不保留旧 API 兼容层。** public nested record、旧消费存储聚合接口和旧构造方式可以直接删除或替换；所有受影响模块必须在同一轮重构中完成迁移。
- `MessageTransportConsumerBinder` 的 transport 回调契约仍属于运行时协议，除非实现 seam 确实要求变化，否则保持其语义不变。

## 3. 分阶段计划

### 阶段 0：补特征测试（前置，约 1–2 天）

在动任何生产代码前，基于当前 46 个用例盘点未覆盖分支并补齐，否则后面每一步都没有安全网。

**0.1 `RecordProcessResult` 全分支黄金路径**

`processRecord` 有 12 种结果（`SUCCESS`、`CONFIRM_PENDING`、`DUPLICATE`、`PARKED`、`PARKED_DUPLICATE`、`RETRY_HANDOFF`、`IN_PROGRESS`、`PREVIOUS_FAILURE_BLOCKED`、`CLAIM_OWNER_LOST`、`DECODE_FAIL`、`HANDLE_FAIL`、`CONSUME_FAIL`），为每种结果写一个特征测试：固定输入 record + 固定 mock store 行为，断言最终结果、store 调用序列、trace 事件 key。重点补当前缺失的：

- `CONFIRM_PENDING`（业务成功但 `markConsumerMessageConsumed` 抛异常）
- `CLAIM_OWNER_LOST`（条件完成返回 false）
- `PREVIOUS_FAILURE_BLOCKED`（批内前缀派发被前序失败拦住）
- `PARKED_DUPLICATE`（claim 命中已停车）

**0.2 并发压力特征测试**

用可控的 mock store + `CountDownLatch` 构造：多批次并发回调 `handleBatch`（跨分区）+ retry 调度器并行执行 + 停车回滚中断，断言 ack 只发生在连续成功区间上、无重复业务调用。现有测试已有部分并发用例（见 `ConsumerRuntimeOrchestratorTest` 中 `CountDownLatch` 的使用），在其上扩展。

**0.3 基线快照**

对几个典型场景（单条成功、批内前 1 条失败后 BLOCK、RETRY_THEN_PARK 全程到停车场）记录 store 调用序列作为基线，重构各阶段 diff 对比。

**完成标准：** 阶段 0 的测试在未改动的代码上全部通过；覆盖率报告确认 `processRecord` / `commitContiguousOffsets` / `processConsumerRetry` 分支全覆盖。

**补充的迁移基线：**

- 记录受影响调用方、构造参数和 public nested record 的迁移清单，明确哪些类型将被删除；
- 允许同步修改 `observability`、`autoconfigure`、samples 和测试，最终以全仓编译及 Spring context 验证为准；
- 将反射触达 private 方法/字段的测试迁移到新模块 seam，删除依赖旧内部结构的测试。

### 阶段 1：纯类型与纯逻辑拆分（低风险，1–2 个 PR，约 2–3 天）

只提取无 orchestrator 闭包依赖的 records、enum 和纯计算逻辑。这个阶段不移动仍依赖运行时状态的协调器，也不引入 `CommitObserver`。

**1.1 提取提交子包 `org.dw.reliablemessage.core.consumer.commit`**

| 当前内部类 | 行号 | 提取为 |
| --- | --- | --- |
| `RecordCompletion` / `RecordCommitDecision` / `RecordCommitToken` / `PartitionCommitKey` / `TransportRecordPosition` | 1545–1566 | 顶层 record |
| `PartitionCommitState` / `PositionState` / `PositionLifecycle` | 1748–1952 | 顶层类；`PartitionCommitGate` 留待阶段 3 与协调器一起移动 |
| `BatchDispatchCoordinator` / `BatchPartitionDispatcher` / `PartitionDispatchQueue` | 1152–1543 | 暂不移动，留待阶段 3 设计 seam |

`PartitionCommitGate` 仍持有运行时状态，阶段 1 不移动；阶段 3 与 ack 协调器一起重新确定其状态所有权。

**1.2 合并两个租约守卫为泛型 `LeaseGuard`**

首次消费与 retry 的租约守卫逐行同构：相同的续租递归调度、活动断言、丢失/关闭标志和租约丢失异常。合并：

```java
final class LeaseGuard implements AutoCloseable {

    @FunctionalInterface
    interface RenewableLease {
        /** @return true 表示续租成功，false 或异常表示租约丢失 */
        boolean renew();
    }

    static LeaseGuard start(RenewableLease lease, Duration leaseTimeout) { ... }
    void assertActive(); // 租约丢失时抛 LeaseLostException
    boolean isActive();
    @Override void close();
}
```

两个调用点各自用 lambda 适配（claim 续租 → `renewConsumerMessageClaim`，retry 续租 → `renewConsumerRetry`）。`RetryLeaseLostException` 改名 `LeaseLostException` 并提升为顶层类。

省约 150 行，消除复制漂移风险。

**1.3 提取公共数据类型与工具**

- `RecordProcessResult`（1953–2004）→ 顶层枚举（包私有构造保留，方法可见性从 private 改包级）。
- `ListenerRuntimeState`（2019–2075）、`ListenerRuntimeSnapshot` / `ListenerBlockedSnapshot`（2011–2017）→ 顶层类型；同步修改 observability、autoconfigure 和测试调用方，删除旧 nested record。
- `ReliableConsumerRebalanceListener`（1092–1151）→ 顶层类。
- 日志字段拼装（`buildReceiveFields` / `buildMessageFields` / `buildParkedFields` / `buildParkFailureFields` / `describeFailure` / `readTraceAttribute` / `readFrameworkAttribute` / `safeString` / `extractDigest`）→ `ConsumerTraceFields` 静态工具类。

**完成标准：** 全部现有测试迁移后 + 阶段 0 新增测试通过；纯类型提取无行为变化；旧 nested record 引用清零；不以主类行数作为门禁。

### 阶段 2：建立业务调用 seam（中等风险，1 个 PR，约 1–2 天）

为首次消费与后台 retry 共用的业务调用定义一个小的 `BusinessMessageInvoker` 内部接口。该 seam 只负责调用注册 listener，不承载 claim、retry 或 ack 状态迁移。

**完成标准：** 首次消费和 retry 均通过同一个 invoker；业务异常、trace scope 和异常传播语义与基线一致；新增 invoker 测试覆盖成功、业务异常和 listener 缺失。

### 阶段 3：按职责提取组件（中等风险，3–4 个独立 PR，约 1 周）

每步先跑阶段 0 的调用序列和迁移基线；允许同步修改跨模块调用方，但保持消费行为和 `handleBatch` 的语义不变。

**3.1 提取 `ConsumerRecordProcessor`**

搬移方法：`processRecord`、`invokeBusinessHandler` 的调用接线、claim 抢占与租约守卫、`handleBusinessFailureDecision`、`scheduleConsumerRetry`、`tryParkFailedRecord`、`parkConsumerClaim`、`rollbackParkedRecord`、`shouldParkFailure`、停车记录构建、反序列化、失败标记和工作记录保存。

依赖注入：消费存储能力接口（阶段 4 后按窄接口注入）、`ReliableMessageDigestGenerator`、`BusinessMessageInvoker`、观测组件、`ConsumerFailureDecisionEngine`。

提取后独立可测；它依赖 `BusinessMessageInvoker`，并保留停车写入与回滚的局部性。

**3.2 提取 `ConsumerRetryProcessor`**

搬移：`processDueConsumerRetries`、`processConsumerRetry`、`handleConsumerRetryFailure`、`parkRetryExhaustedRecord`、`releaseConsumerRetry`、`releaseConsumerBlock`、`buildConsumerRetryOwner`、`buildConsumerRetryRecordId`、`buildConsumerBlockRecordId`。

retry processor 通过阶段 2 的 `BusinessMessageInvoker` 调用业务，不反向依赖 record processor。retry scheduler 的所有权一并迁移，并明确 stop 时的取消和在途任务等待语义。

**3.3 提取 `ContiguousAckCoordinator`**

搬移：`handleBatch`、`awaitBatchCompletion`、`dispatchRecord`、`handleDispatchRejected`、`isDurableBlockActive`，并把 `PartitionCommitGate`、`PartitionExecutionGate` 作为内部实现。先定义“完成事件 → 连续提交决策”的窄接口，再决定哪些类型进入 `commit` 子包，避免同时存在两个职责重叠的 coordinator。

**3.4 提取 `ConsumerLifecycleManager`**

搬移：`start` / `stop` / `pauseListener` / `resumeListener` / `listenerSnapshots` / `getBlockedListenerCount` / `getBlockedPartitionCount` / `waitForInFlightTasks` / `assertConsumerInfrastructureAvailable` / `refreshBlockedPartitions`。

此后 `ConsumerRuntimeOrchestrator` 保留：构造装配、`handleBatch` 委托（transport binder 依赖该回调签名）、对四个组件的门面转发。

**完成标准：** 每个组件有独立测试类；基线快照的 store 调用序列、ack 连续性、trace key、停止等待语义一致；所有受影响模块完成迁移并通过全仓编译和 Spring context 测试。主类行数只记录，不作为门禁。

### 阶段 4：消费存储接口隔离（中等风险，1–2 个 PR，约 2–3 天）

现有接口按能力拆分，并补齐当前清单遗漏的幂等查询、工作记录和复合交接能力：

```java
ConsumerClaimStore      // tryClaimConsumerMessageRecord / markConsumed / markFailed / renewClaim
                         // markRetryWaiting / isRetryWaiting / isRetryExhausted
                         // markConsumedAfterRetry / markFailedAfterRetry / parkAfterRetry
                         // parkConsumerMessageRecord / deleteConsumerMessageRecord
ConsumerRetryStore      // saveRetryRecord / findDueRetryRecords / tryAcquireRetry / renewRetry
                         // markRetryCompleted / rescheduleRetryRecord / releaseRetry
                         // deleteRetryRecord / markRetryOrphaned
ConsumerParkedStore     // saveParkedRecord / deleteParkedRecord / findParkedRecord(s)
                         // tryAcquireParkedReplay / releaseParkedReplay / renewParkedReplay
                         // markParkedRecordReplayed / completeParkedReplay
ConsumerBlockStore      // saveBlockRecord / findBlockingBlockRecord / deleteBlockRecord
                         // markBlockRetryExhausted
ConsumerCommitLedger    // saveCommitRecord / markCommitAcked / markCommitOffsetSaved
                         // findLatestAckedConsumerCommit
ConsumerOffsetStore     // findOffset / saveOffset
ConsumerIdempotencyStore // isConsumed
ConsumerWorkStore       // saveConsumerWorkRecord
ConsumerRetryHandoff    // handoffConsumerMessageToRetry
```

迁移策略：

- 直接删除消费存储聚合接口，Spring bean、autoconfigure、observability、Mongo 实现和 samples 一次性改为按能力注入；不保留 deprecated 聚合接口。
- `handoffConsumerMessageToRetry` 单独作为复合操作 seam，不归入普通 retry CRUD；实现必须继续保证 claim、retry、block 的原子交接不变。
- Mongo 实现按职责拆为 7 个 Adapter：claim（同时提供幂等查询）、retry、parked、block、commit（同时提供 offset）、work 和 retry handoff；不再保留消费总存储实现。
- block 与 handoff 之间通过包级 `MongoPendingHandoffBlockReader` 解耦；retry 扫描通过包级 `MongoPendingHandoffRecovery` 触发待恢复交接，不向 core 暴露 Mongo 策略。
- JDBC 渐进实现不属于本次重构；本次只保证能力接口职责清晰，不为未来实现保留旧聚合入口。

可选后续（单独提案）：为 store 层补一张显式状态迁移图文档（`ConsumerMessageState` 的合法迁移与各方法的守卫条件），把"状态机活在 CAS 条件里"这一事实文档化，替代 State 模式。

**完成标准：** 各组件构造参数只暴露真实能力接口；复合交接操作有原子性测试；Mongo bean、autoconfigure、observability 和 samples 完成迁移并编译通过；代码库中不存在旧聚合接口或 Mongo 总存储实现引用。

## 4. 风险清单

| 风险 | 概率 | 缓解 |
| --- | --- | --- |
| 提取协调器时误改内部类与外部字段的闭包引用语义 | 中 | 阶段 1 只提取纯类型；阶段 3 先定义完成事件与状态观察 seam，再移动协调器 |
| retry 与首次消费业务调用产生重复或循环依赖 | 高 | 阶段 2 先建立 `BusinessMessageInvoker`，两个 processor 共同依赖它 |
| 租约守卫合并后两处调用点行为漂移 | 低 | 两处续租 lambda 各写单测：续租成功 / 续租失败 / close 中断 |
| `processRecord` 提取后失败分支顺序变化 | 中 | 阶段 0 特征测试全分支覆盖；提取时逐行搬运不改写 |
| 停车两步写入的回滚语义被拆散 | 中 | `tryParkFailedRecord` + `parkConsumerClaim` + `rollbackParkedRecord` 作为一个整体搬移，不拆到不同类 |
| store 接口拆分后能力遗漏或职责交叉 | 中 | 单独建模 `ConsumerIdempotencyStore`、`ConsumerWorkStore`、`ConsumerRetryHandoff`；先画出调用关系，再一次性迁移实现和调用方 |
| public nested record 和聚合 store 接口删除导致迁移遗漏 | 中 | 同一轮修改所有调用方；以全仓 `rg` 零引用、编译和 Spring context 测试作为门禁 |
| 并发回归（跨 batch 分区门闩、in-flight 等待） | 中 | 阶段 0.2 压力测试在每个 PR 里必跑 |

## 5. 执行顺序与验收汇总

```
阶段 0  补特征测试（不动生产代码）
  └─ 验收：新测试在现有代码上全绿
阶段 1  纯类型与纯逻辑拆分
  └─ 验收：全测试绿 + 旧类型引用清零 + 无行为变化
阶段 2  建立 BusinessMessageInvoker seam
  └─ 验收：首次消费与 retry 共用调用路径，异常语义一致
阶段 3  组件提取（record → retry → ack → lifecycle）
  └─ 验收：每 PR 基线快照、ack 连续性、停止语义一致；受影响模块同步迁移
阶段 4  store 能力接口隔离
  └─ 验收：组件只依赖窄接口，复合交接原子性不变，聚合接口及旧类型引用清零
```

总工作量估算：9–14 个工作日（含测试与 review）。阶段之间可独立暂停；每个阶段结束都必须保持系统可发布。

## 6. 重构后的目标形态

```
org.dw.reliablemessage.core.consumer
├── ConsumerRuntimeOrchestrator        # 门面：装配 + handleBatch 回调 + 生命周期转发
├── ConsumerLifecycleManager           # start/stop/pause/resume/快照
├── ContiguousAckCoordinator           # 批次派发 + 连续区间 ack 编排
├── ConsumerRecordProcessor            # 单条处理：claim/租约/失败决策/停车
├── ConsumerRetryProcessor             # 应用侧重试调度与耗尽处理
├── LeaseGuard                         # 泛型租约守卫（claim 与 retry 共用）
├── ConsumerTraceFields                # 日志字段拼装
└── commit/                            # 仅在 seam 明确后保留纯逻辑类型
    ├── PartitionCommitState / PositionState
    └── (records/enums)

org.dw.reliablemessage.api.port
├── ConsumerClaimStore / ConsumerRetryStore / ConsumerParkedStore
├── ConsumerBlockStore / ConsumerCommitLedger / ConsumerOffsetStore
├── ConsumerIdempotencyStore / ConsumerWorkStore / ConsumerRetryHandoff
```

预期收益：理解成本从"读完 2075 行才能改一行"变为"按问题定位到 150–400 行的单一职责类"；`LeaseGuard` 等并发原语可独立演化；store 能力边界显式后，后续实现其他存储 adapter 时不再被无关能力拖入。

## 7. 实施验收记录（2026-09-01）

本节把计划项映射到当前代码和可重复执行的验证，不以文件存在或主类行数单独判定完成。文档顶部状态按实际验收结果维护：代码、结构和门禁均通过后标记实施完成；仍有未通过或被跳过的验收项时，必须同时保留对应的未闭环风险。

### 7.1 阶段逐项审计

| 阶段 | 实施证据 | 测试与验收证据 | 状态 |
| --- | --- | --- | --- |
| 0.1 `RecordProcessResult` 黄金路径 | `ConsumerRecordProcessorGoldenPathTest` 直接驱动提取后的 `processRecord`；`PREVIOUS_FAILURE_BLOCKED` 由批次协调器产生，不属于单条 processor | 覆盖单条处理的 11 种结果，断言最终结果、关键 store 调用顺序、observation result 和结构化日志 `rm.event`；`ContiguousAckCoordinatorTest` 覆盖第 12 种 `PREVIOUS_FAILURE_BLOCKED` | 已完成 |
| 0.2 并发压力 | `ConsumerRuntimeConcurrencyTest` 使用 latch 并发执行多个跨分区 batch，并让 retry 与停车回滚路径并行 | `@RepeatedTest(5)` 验证同分区前序失败时后序业务不执行、其他分区继续 ack、无重复业务调用 | 已完成 |
| 0.3 基线快照 | 黄金路径和 retry 定向测试分别固定首次消费、失败阻断、`RETRY_THEN_PARK` 的调用序列 | 测试使用 Mockito `InOrder`/调用次数与 ack 前缀断言保持重构前语义 | 已完成 |
| 0 迁移基线 | 原 private 反射测试已迁移到提取组件的包级 seam；public nested 类型调用方已迁移 | 全仓编译、Spring context 测试通过，旧引用扫描为零 | 已完成 |
| 1.1 commit 类型 | `consumer.commit` 下已提取 commit records、`PartitionCommitState`、`PositionState` 等类型；协调状态由 `ContiguousAckCoordinator` 持有 | `ContiguousAckCoordinatorTest` 直接覆盖连续提交规则 | 已完成 |
| 1.2 `LeaseGuard` | 首次消费与 retry 的租约守卫合并为 `LeaseGuard`，统一抛出顶层 `LeaseLostException`；首次消费和 retry 均以续租 lambda 适配 | `LeaseGuardTest` 覆盖续租成功、返回 false、续租异常和 close 取消；两个 processor 的测试覆盖各自调用点 | 已完成 |
| 1.3 公共类型与工具 | `RecordProcessResult`、runtime snapshot/state、rebalance listener 已提取为顶层类型；日志字段集中到 `ConsumerTraceFields` | 旧 nested 类型和旧 guard 名称由 `rg` 零引用门禁验证 | 已完成 |
| 2 `BusinessMessageInvoker` | `ConsumerRecordProcessor` 与 `ConsumerRetryProcessor` 共同依赖 `BusinessMessageInvoker`，默认实现为 `DefaultBusinessMessageInvoker` | `DefaultBusinessMessageInvokerTest` 覆盖成功、业务异常和 listener 缺失；缺失 listener 转换为受控 `ReliableMessageHandleException` | 已完成 |
| 3.1 record processor | claim、反序列化、租约、失败决策、retry handoff、停车及回滚集中在 `ConsumerRecordProcessor` | 黄金路径测试覆盖 11 种单条结果及 store 调用顺序 | 已完成 |
| 3.2 retry processor | 到期扫描、抢占/续租、业务调用、重调度、耗尽停车、scheduler start/stop 集中在 `ConsumerRetryProcessor` | `ConsumerRetryProcessorTest` 覆盖 orphan、抢占拒绝、成功序列、claim CAS 失败释放、租约丢失、`RETRY_THEN_PARK`、扫描异常隔离、防重复启动及 stop 取消 | 已完成 |
| 3.3 ack coordinator | batch 派发、分区执行门闩、完成事件与连续 offset 提交集中在 `ContiguousAckCoordinator` | 测试验证 `RETRY_HANDOFF` 后同分区后续消息不进入 processor，且只 ack 连续成功前缀；`commitContiguousOffsets` 源码业务分支全覆盖 | 已完成 |
| 3.4 lifecycle manager | start/stop/pause/resume、快照、blocked 刷新和 in-flight 等待集中在 `ConsumerLifecycleManager`；orchestrator 仅装配和转发 | `ConsumerLifecycleManagerTest` 覆盖 listener 缺失、基础设施缺失在 bind 前失败、pause/resume、stop 顺序及等待 in-flight | 已完成 |
| 4 store 接口隔离 | 已删除旧消费存储聚合接口；拆为 `ConsumerClaimStore`、`ConsumerRetryStore`、`ConsumerParkedStore`、`ConsumerBlockStore`、`ConsumerCommitLedger`、`ConsumerOffsetStore`、`ConsumerIdempotencyStore`、`ConsumerWorkStore`、`ConsumerRetryHandoff`；Mongo 生产代码由 7 个职责 Adapter 提供全部九个 port 能力 | processor/lifecycle 构造参数只暴露实际依赖；Mongo bean、autoconfigure、observability 与测试均已迁移；旧聚合接口和总存储实现引用最终 `rg` 扫描为零 | 已完成 |

### 7.2 消费存储能力组合约束

窄 port 表达调用方需要的最小能力，但不意味着 9 个能力可以任意跨 provider 拼接。每个实现窄 port 的 Adapter 必须同时实现
`ConsumerStorageAdapter`，声明稳定的 `providerId` 和准确的 `ConsumerStorageCapability` 集合。自动配置在创建消费运行时前校验：
缺失或重复候选、未声明实际能力、空 provider，以及一致性组 provider 不一致都会以明确的配置异常终止启动。

一致性组是可替换的最小单位：`MESSAGE_LIFECYCLE` 包含 `CLAIM`、`IDEMPOTENCY`、`RETRY`、`BLOCK`、`RETRY_HANDOFF`；
`PARKED_REPLAY` 包含 `CLAIM`、`PARKED`；`COMMIT_PROTOCOL` 包含 `COMMIT`、`OFFSET`。`WORK` 可以独立替换。
这项约束避免把例如 Mongo claim、Redis retry 和 Mongo handoff 组合成语义非法的运行时。默认 Mongo Adapter 的 providerId 为
`mongo`，不提供旧总存储门面、旧 Bean 名称或旧构造方式兼容层。

### 7.3 结果归属与覆盖率口径

- `ConsumerRecordProcessor.processRecord` 产生 11 种单条结果：`SUCCESS`、`CONFIRM_PENDING`、`DUPLICATE`、`PARKED`、`PARKED_DUPLICATE`、`RETRY_HANDOFF`、`IN_PROGRESS`、`CLAIM_OWNER_LOST`、`DECODE_FAIL`、`HANDLE_FAIL`、`CONSUME_FAIL`。
- 第 12 种 `PREVIOUS_FAILURE_BLOCKED` 是 `ContiguousAckCoordinator` 在同分区前序失败后生成的批次协调结果，不能通过直接调用 `processRecord` 产生。
- JaCoCo 报告中，`ConsumerRecordProcessor.processRecord` 为 127/127 行、30/42 分支；未命中的 12 个分支全部是两处 try-with-resources 生成的 close/suppressed-exception 字节码边。
- `ConsumerRetryProcessor.processConsumerRetry` 为 13/14 分支；剩余 1 个是 try-with-resources 对 `LeaseGuard.start()` 返回值生成的 resource-null 字节码边，而该工厂按契约必定返回非 null。
- `ContiguousAckCoordinator.BatchDispatchCoordinator.commitContiguousOffsets` 为 31/31 行、22/22 分支。
- 因此验收结论是“源码业务决策分支已覆盖”，不是“JaCoCo 原始分支 100%”；不通过 static mock 返回不可能的 null 或人为制造 `close()` 异常来刷覆盖率。

### 7.4 收敛结果

- `ConsumerRuntimeOrchestrator` 由基线 2075 行收敛为 105 行，只负责构造装配、`handleBatch` 委托和生命周期门面转发。
- 独立组件当前为：`ConsumerRecordProcessor`、`ConsumerRetryProcessor`、`ContiguousAckCoordinator`、`ConsumerLifecycleManager`、`LeaseGuard`、`BusinessMessageInvoker`、`ConsumerTraceFields`。
- 不保留旧消费存储聚合接口、旧 nested records、旧双租约守卫或旧构造方式兼容层。

### 7.5 最终门禁

- 可靠消息聚合测试：`mvn -f quick-start-boot-reliable-message/pom.xml test`，42 个 reactor 模块全部 `SUCCESS`，退出码 0；core 执行 122 个测试，失败 0、错误 0、跳过 0。
- 全仓测试：仓库根目录执行 `mvn test -q`，退出码 0。
- 旧引用扫描：旧消费存储聚合接口名称、旧消息保存方法、旧 lease guard/exception 和旧 private nested 类型均无结果。
- 结构残留：`git ls-files quick-start-boot-reliable-message | rg '(^|/)target/'` 无结果；本次迁移涉及的非构建空目录已清理。
- 编码门禁：`--check-question-runs` 检查 53 个现存变更文件，`--preset active-source` 检查 1413 个仓库源码/文本文件，均为 `skipped=0`、`missing=0` 并通过。

### 7.6 Testcontainers 风险闭环

- reliable-message 聚合此前继承 Testcontainers 1.20.6，Docker 客户端以 API 1.32 请求当前 Docker Desktop，导致 11 个容器测试被跳过。
- 已在 reliable-message 聚合 POM 导入 Testcontainers BOM，并统一升级到 1.21.4；依赖树确认 `junit-jupiter`、`testcontainers`、`kafka` 和 `mongodb` 均解析为 1.21.4。
- 自动配置定向测试已实际启动 Mongo replica set 与 Kafka 容器并通过；完整 reliable-message 聚合测试的 11 个原跳过测试也已实际执行并通过，包含 benchmark smoke 和 Kafka consumer sample E2E；该兼容性风险已闭环。
