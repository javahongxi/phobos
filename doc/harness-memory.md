# Harness 长期记忆开关解析

babi-agent 当前**主动关闭**了 AgentScope Harness 的长期记忆能力，位置在 `babi-agent/.../config/AgentConfiguration.java`（CLI 模式同理，见 `BabiAgentCli.java`）：

```java
.disableMemoryTools()          // Not needed for now
.disableMemoryHooks()          // Disable MemoryFlush + MemoryMaintenance middleware
```

核心结论：这两个开关**互相独立**，各自关闭一半能力；`MEMORY.md` 注入 system prompt 的条件是「两者不同时关闭」，所以只要打开任意一个，长期记忆就会开始生效。打开后最大的代价是 **每轮额外一次 flush LLM 调用**（token 成本回退），最大的收益是**跨会话记住用户偏好与事实**。

## 1. 现状：babi-agent 没有任何长期记忆

| 机制 | 现状 | 性质 |
|------|------|------|
| `stateStore`（`JsonFileAgentStateStore` → `~/.babi/sessions/`） | 启用 | **同会话**历史持久化，重启保留，不是跨会话记忆 |
| 本地知识库 RAG（`JsonFileVectorStore`） | 启用 | 检索外部文档，不是 agent 自身记忆 |
| Harness MemoryTools | `disableMemoryTools()` 关闭 | — |
| Harness MemoryHooks | `disableMemoryHooks()` 关闭 | — |
| `DELETE /api/chat/memory` | 存在 | 因 hooks 关闭，`MEMORY.md` 通常不会生成，接口基本是空操作 |

## 2. 打开 MemoryTools 的效果（去掉 `disableMemoryTools()`）

框架在 toolkit 中**注册 4 个工具**：

| 工具 | 作用 |
|------|------|
| `memory_save` | agent 主动把事实写入 `MEMORY.md` + 当日流水账 `memory/YYYY-MM-DD.md`（append-only，去重与裁剪交给后台 consolidator） |
| `memory_search` | 关键词检索所有记忆文件（`MEMORY.md` 与 `memory/*.md`） |
| `memory_get` | 读取指定记忆文件 |
| `thread_search` | 检索历史会话记录（journal 启用时注册的 `ThreadHistoryTool`） |

同时系统提示词发生三处变化（`WorkspaceContextMiddleware`）：

1. 新增 **Memory Recall** 指引段——引导模型在回答"以前的工作/决策/日期/人物/偏好/待办"前先检索记忆；
2. 新增 **Persistence** 指引段——明确要求**不要用 `write_file`/`edit_file` 改 `MEMORY.md`，必须走 `memory_save`**（消除 LLM 自选文件名或漏写日流水账的不确定性）；
3. 上下文被截断时的提示从「纯文本提示」变为「引导使用 `memory_search` 找回」（`TRUNCATION_NOTICE_PLAIN` → `TRUNCATION_NOTICE_WITH_SEARCH`）。

> 注意：只开 tools 时，`memory_save` 由模型自主决定是否调用，**零额外 LLM 调用**，对 token 最友好。

## 3. 打开 MemoryHooks 的效果（去掉 `disableMemoryHooks()`）

框架注册**两个中间件**：

### 3.1 MemoryFlushMiddleware（第一层·日流水账）

- 触发点：默认 `FlushTrigger.always()`，即**每次 `call()` 结束都跑一次** flush LLM 调用；
- 行为：用 `flushPrompt`（默认 `MemoryFlushManager.DEFAULT_FLUSH_PROMPT`）从对话窗口抽取长期事实，**追加**到 `memory/YYYY-MM-DD.md`；
- 执行方式：响应流结束后经 `doOnComplete` 以 **fire-and-forget 异步**启动，**不阻塞**当前 `call()` 返回；
- 另有两个触发点（babi 当前不生效）：压缩前预提取（`flushBeforeCompact`，默认 true）、上下文溢出兜底。

### 3.2 MemoryMaintenanceMiddleware（第二层·策划后长期记忆）

- 行为：周期性 LLM 合并去重，把日流水账整体**重写**进 `MEMORY.md`；
- 默认最小间隔 `DEFAULT_CONSOLIDATION_MIN_GAP = 30 分钟`（首次符合条件的调用立即放行）；
- 顺带做保留期清理：`dailyFileRetentionDays`（日流水账归档）、`sessionRetentionDays`（删 session JSONL）。

### 3.3 系统提示词变化

新增一句「记忆会被自动抽取」的 Persistence 说明。若**只开 hooks 不开 tools**，提示词走 `MEMORY_PERSISTENCE_HEADER_HOOKS_ONLY` + `MEMORY_WRITE_FILE_GUARD`（禁止用文件工具直接写记忆路径）。

## 4. 两者叠加：MEMORY.md 注入

```java
private boolean includeMemoryContext() {
    return !(disableMemoryTools && disableMemoryHooks);
}
```

当前两个都关 → `MEMORY.md` **完全不注入**；**只要打开任意一个**，`MEMORY.md` 就会作为参考材料注入 `HARNESS_CONTEXT`，每轮推理都携带长期记忆。

两层记忆的分工：第一层只追加不去重，第二层周期性整体重写，**两层互不覆盖**；注入 system prompt 的永远只有第二层 `MEMORY.md`。

## 5. 对 babi-agent 的实际影响

| 影响面 | 说明 |
|--------|------|
| **Token 成本** | 最大代价。flush 默认每轮一次额外 LLM 调用，consolidation 定期再来一次，且默认复用主模型。与已做的 agent 模块 token 优化相冲突 |
| **响应延迟** | 基本不受影响——flush 在流结束后异步执行，不阻塞返回 |
| **文件落盘** | 记忆写到 workspace 下 `MEMORY.md` 与 `memory/YYYY-MM-DD.md`，按 sessionId 命名空间隔离（`WorkspaceManager.resolveRuntimeDataPath`），与 `BabiAgentController` 中删除 `workspacePath/sessionId/MEMORY.md` 的路径一致；`DELETE /api/chat/memory` 从此真正生效 |
| **与现有机制冲突** | 无直接冲突。已 `disableCompaction()`，所以「压缩前 flush」路径不会触发，只剩 per-call flush；自建 `ContextTruncateMiddleware(30)` 照常工作 |
| **Prompt 膨胀** | 多出 memory 指引段 + `MEMORY.md` 全文注入，起始 token 上升 |

## 6. 开启建议

按成本从低到高：

1. **只开 tools（推荐）**：去掉 `disableMemoryTools()`，保留 `disableMemoryHooks()`。agent 自主 `memory_save` / `memory_search`，零额外 LLM 调用即可获得跨会话记忆。
2. **只开 hooks + 节流**：
   ```java
   .memory(MemoryConfig.builder()
       .flushTrigger(MemoryConfig.FlushTrigger.throttled(Duration.ofMinutes(10)))
       .model(轻量模型)   // 记忆操作用更便宜的模型
       .build())
   ```
   `THROTTLED` 只影响 per-call flush，后台 consolidation 仍按 30 分钟节奏跑。
3. **只开 hooks + `flushTrigger(never())`**：只在压缩发生时 flush（babi 已关压缩 → 实际几乎不 flush），后台 consolidation 仍跑。
4. **两个全开**：能力最全，但每轮多一次 LLM 调用，成本最高。

> 想把 flush + 后台维护**全部**关掉用 `.disableMemoryHooks()`；`flushTrigger(NEVER)` 只关 per-call flush，后台 consolidation 仍跑。

## 相关代码位置

babi 侧：

| 关注点 | 文件 |
|--------|------|
| Web 模式 Agent 构建（两处 disable） | `babi-agent/.../config/AgentConfiguration.java` |
| CLI 模式 Agent 构建（两处 disable） | `babi-agent/.../BabiAgentCli.java` |
| `DELETE /api/chat/memory` | `babi-agent/.../controller/BabiAgentController.java` |
| 自建上下文截断 | `babi-agent/.../middleware/ContextTruncateMiddleware.java` |

框架侧（agentscope-java / agentscope-harness）：

| 关注点 | 类 |
|--------|-----|
| 两个 builder 开关 | `io.agentscope.harness.agent.HarnessAgent.Builder` → `disableMemoryTools()` / `disableMemoryHooks()` |
| 记忆工具注册 | `HarnessAgent`（`MemorySearchTool` / `MemoryGetTool` / `MemorySaveTool` / `ThreadHistoryTool`） |
| 记忆工具实现 | `io.agentscope.harness.agent.tool.MemorySaveTool` / `MemorySearchTool` / `MemoryGetTool` |
| flush 中间件 | `io.agentscope.harness.agent.middleware.MemoryFlushMiddleware` |
| 后台维护中间件 | `io.agentscope.harness.agent.middleware.MemoryMaintenanceMiddleware` |
| 抽取 / 合并逻辑 | `io.agentscope.harness.agent.memory.MemoryFlushManager` / `MemoryConsolidator` |
| 统一配置 | `io.agentscope.harness.agent.memory.MemoryConfig`（`flushTrigger` / `consolidationMinGap` / `model` / prompts） |
| 提示词与 `MEMORY.md` 注入 | `io.agentscope.harness.agent.middleware.WorkspaceContextMiddleware` |
| 记忆文件路径解析 | `io.agentscope.harness.agent.workspace.WorkspaceManager` → `resolveRuntimeDataPath` / `getMemoryDir` |
| 官方文档 | `docs/v2/zh/docs/harness/memory.md` |
