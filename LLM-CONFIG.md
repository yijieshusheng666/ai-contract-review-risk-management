# 模型接入配置（LLM Configuration · BYOK）

> 面向"想用 AI 审稿"的使用者：配置 API Key 后，合同预审的语义分析环节才会真正调用大模型。
> 未配置时系统照常可用，但只做确定性规则比对，报告会明确标注降级原因。

## 零、按用户隔离（BYOK）

**每位用户各自配置自己的模型，配置只属于创建者本人。**

- 入口：左侧导航 **我的模型配置**（`/model-settings`），**所有登录用户**都能用，不需要管理员权限
- 隔离：列表、启用、编辑、删除全部带 `owner_id` 条件；访问他人配置一律按"不存在"返回，不泄露他人是否配置过模型
- 生效：**谁触发审查，就用谁的模型配置执行**。审查任务在创建时把触发人写入 `review_task.owner_id`，异步线程据此解析配置（`ThreadLocal` 在异步线程中拿不到当前用户，必须显式传递）
- 互斥：同一用户同一时刻只有一条 `enabled=1`；不同用户互不影响，可以各自启用不同的模型

这样设计的原因：API Key 是个人资源（涉及费用与配额），集中共享会让一个人配的 Key 被全公司消耗，出问题也无法追溯。BYOK 让每人对自己发起的调用负责。

## 一、为什么需要配置

系统的审查分两条腿：

| 环节 | 依赖 | 未配置模型时 |
|---|---|---|
| 规则比对 | `RuleEngine` + 条款规则库 | 正常执行，结论完整 |
| 语义分析 | 大模型（OpenAI 兼容协议） | 跳过，标注"未完成" |

规则库只能覆盖**写死的确定性条件**（如"违约金比例 > 30%"）。像"这条免责条款是否显著提示""争议解决约定是否实际可执行"这类需要理解语义的判断，必须依赖模型。所以想获得完整的 AI 审查能力，配置 API Key 是必要前提。

## 二、支持的供应商

统一按 **OpenAI 兼容协议** 接入，只要对方提供 `POST {base_url}/chat/completions` 形态的接口即可。系统内置了常见供应商的预设（仅用于自动填充地址与模型名，不做硬限制）：

| 供应商 | 默认地址 | 默认模型 | 说明 |
|---|---|---|---|
| OpenAI | `https://api.openai.com/v1` | `gpt-4o-mini` | 需可访问境外网络 |
| DeepSeek | `https://api.deepseek.com/v1` | `deepseek-chat` | 国内直连，性价比高 |
| 通义千问 | `https://dashscope.aliyuncs.com/compatible-mode/v1` | `qwen-plus` | 阿里云百炼兼容模式 |
| 智谱 GLM | `https://open.bigmodel.cn/api/paas/v4` | `glm-4-plus` | 国内直连 |
| 月之暗面 | `https://api.moonshot.cn/v1` | `moonshot-v1-8k` | 国内直连 |
| 自定义 | — | — | 任何兼容协议的服务 |

## 三、操作步骤

1. 用**任意账号**登录（不需要管理员）
2. 左侧导航点 **我的模型配置**
3. 点击右上角 **添加模型**
4. 选择供应商（自动填充地址与模型名，可手动改）
5. 填入 **API Key**（输入框默认掩码，可点"显示"核对）
6. 点 **测试连接** —— 系统会发一次真实的最小请求
7. 测试通过后保存，回到列表点 **设为启用**

启用后，`/api/llm-configs/status` 对你返回 `available: true`，此后**由你触发**的合同预审即走语义审查。

## 四、接口地址的三种写法都能识别

用户常常不确定该填到哪一层，服务端做了归一化（`LlmConfigService.chatEndpoint`）：

```
https://api.deepseek.com/v1                    → 自动追加 /chat/completions
https://api.deepseek.com/v1/                   → 去掉尾斜杠再追加
https://api.deepseek.com/v1/chat/completions   → 原样使用
```

## 五、数据表

`llm_config`（`db/schema.sql`，增量脚本 `db/migration_llm_config.sql` / `db/migration_llm_config_per_user.sql`）：

| 字段 | 说明 |
|---|---|
| `owner_id` | 所属用户，配置按用户隔离 |
| `name` | 配置名称，用于区分环境 |
| `provider` | 供应商标识，仅作展示 |
| `base_url` | 接口地址 |
| `api_key` | API Key（设置 DATA_KEY 时加密保存，接口返回脱敏） |
| `model` | 模型名称 |
| `temperature` | 采样温度，默认 0 保证可复现 |
| `max_tokens` | 单次响应上限 |
| `timeout_ms` | 读取超时 |
| `json_mode` | 是否发 `response_format: json_object` |
| `enabled` | 1 为该用户当前生效配置，**同一用户唯一** |
| `verify_status` | `UNVERIFIED` / `SUCCESS` / `FAILED` |
| `verify_note` | 最近一次测试连接的说明 |

`review_task.owner_id`：记录触发人，异步审查据此取该用户的模型配置。

### 关于 API Key 的安全处理

- 配置独立的 DATA_KEY 后，新写入的密钥将加密保存。旧明文配置需要重新保存。更换模型地址时须重新输入 API Key。详见 README。
- 接口返回**一律脱敏**（`sk-1****klmn`），前端拿不到明文
- 编辑时 Key 输入框留空表示"不修改"，避免把脱敏值（含 `****`）误存回库
- 生产环境建议改用环境变量注入（`app.llm.api-key`），或在数据库层加密

## 六、配置来源优先级

`LlmClient.resolve(ownerId)` 按顺序取：

1. 该用户 `llm_config` 中 `enabled=1` 的条目
2. `application.yml` 的 `app.llm.*`（需 `enabled: true` 且 `api-key` 非空，作为兜底）
3. 都没有 → `available(ownerId) = false`，降级为规则审查

这样容器化部署可以用环境变量做全局兜底，个人日常调整则在自己的配置页改，两种方式都支持。

## 七、接口清单

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/api/llm-configs` | 已登录 | 我的配置列表（Key 脱敏） |
| GET | `/api/llm-configs/providers` | 已登录 | 供应商预设 |
| GET | `/api/llm-configs/status` | 已登录 | 我的当前生效状态 |
| POST | `/api/llm-configs` | 已登录 | 新增 |
| PUT | `/api/llm-configs/{id}` | 已登录 | 修改（重置验证状态） |
| DELETE | `/api/llm-configs/{id}` | 已登录 | 删除（生效中拒绝） |
| POST | `/api/llm-configs/{id}/enable` | 已登录 | 设为生效（同用户互斥） |
| POST | `/api/llm-configs/{id}/disable` | 已登录 | 停用 |
| POST | `/api/llm-configs/{id}/test` | 已登录 | 测试连接 |

权限统一为 `isAuthenticated()`：模型配置是个人资源，不需要 `config:write`。越权访问他人配置返回 404（而非 403），避免通过 ID 探测他人是否配置过模型。

## 八、失败时的提示

测试连接会把常见错误翻译成可操作的说明，而不是抛原始 JSON：

| 状态码 | 提示 |
|---|---|
| 401 | 鉴权失败：API Key 无效或已过期 |
| 403 | 无访问权限：请确认该 Key 已开通对应模型 |
| 404 | 接口不存在：请检查地址是否正确，常见形态为 `https://域名/v1` |
| 429 | 请求频率或额度超限 |
| 400 | 请求被拒绝：多为模型名不存在或参数不支持（可尝试关闭 JSON 模式） |
| 超时 | 连接/读取超时，境外供应商可能需代理 |

## 九、降级行为（重要）

配置存在但调用失败时，系统**不会假装审查成功**：

- 每个条款的 `semanticStatus` 标记为 `FAILED`
- 报告「语义分析说明」章节写明"共 N 个条款语义分析未完成，已降级为规则比对"
- 报告抬头 `审查模型` 字段仍显示配置的模型名，便于追溯是哪个模型出的问题

这是刻意的设计：审查结论关系到合同风险，宁可明确告知能力不足，也不能给出看似完整实则缺失依据的报告。
