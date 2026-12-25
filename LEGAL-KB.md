# 法律依据知识库与合同比对模块说明

本模块把官方免费的法律与合同范本资源接入系统的审查链路，使每一条风险判断都能追溯到可核对的官方出处，并支持合同正文与市场监管总局示范文本的自动比对。

## 一、官方资源与职责分工

| 官方站点 | 在系统中的作用 | 落库位置 |
|---|---|---|
| 国家法律法规数据库 `flk.npc.gov.cn` | 宪法、法律、行政法规、地方性法规、司法解释的权威版本与效力状态；《民法典》合同编为核心依据 | `legal_source`、`legal_provision` |
| 最高人民法院官网/公报 `court.gov.cn` | 司法解释原文、答记者问与起草组解读；重点纳入法释〔2023〕13号 | `legal_source`、`legal_provision` |
| 国务院政策文件库 `gov.cn` | 行政法规、部门规章的权威版本；含《合同行政监督管理办法》 | `legal_source` |
| 全国合同示范文本库 `htsfwb.samr.gov.cn` | 合同示范文本目录、GF 编号、风险提示、签章规范、重点条款；作为比对基准 | `official_template`、`baseline_rule` |

行业专用示范文本（如住建部建设工程施工合同系列）在 `official_template.industry_only = 1` 并标注 `obtain_dept`，系统在列表与比对首页提示到对应主管部门获取最新版本，不替代部门原文。

## 二、数据库结构

新增 5 张表，并在既有表上追加依据字段：

- `legal_source`：来源目录，含 `source_type`、`authority`、`doc_no`、`version_no`、`publish_date`、`effective_date`、`abolish_date`、`validity`、`official_url`、`mirror_url`、`industry`、`obtain_dept`、`caveat`
- `legal_provision`：条文摘录，含 `article_no`、`content`、`topic`、`keywords`、`business_note`，唯一键 `(source_id, article_no)`
- `official_template`：示范文本条目，含 `gf_no`、`risk_notice`、`key_clauses`（JSON）、`equality_note`、`seal_note`、`industry_only`、`obtain_dept`
- `baseline_rule`：由官方风险提示、签章规范、对等性与重点条款转化而来的比对规则，`trigger_expr` 与 `clause_rule` 语法一致，复用 `RuleEngine`
- `baseline_diff`：按合同版本保存的比对结果
- `template` 追加 `official_template_id`、`official_name`、`gf_no`、`official_url`、`baseline_flag`
- `clause_rule` 追加 `legal_basis`、`basis_topic`、`source_url`
- `risk_item` 追加 `legal_basis`、`basis_url`（命中时快照）

初始化顺序：`schema.sql` → `data.sql` → `data_legal.sql`。

已初始化的库升级：执行 `migration_legal_basis.sql`（加列）→ `migration_legal_basis_data.sql`（补 `clause_rule` 与 `template` 的依据数据）→ `data_legal.sql`（新增知识库）。

## 三、接口

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/api/legal/sources` | `rule:read` | 来源目录，可按类型、关键词、是否仅现行有效过滤 |
| GET | `/api/legal/sources/{id}/provisions` | `rule:read` | 某来源下的条文 |
| GET | `/api/legal/provisions` | `rule:read` | 条文检索，支持主题、来源、关键词 |
| GET | `/api/legal/provisions/{id}/citation` | `rule:read` | 正式引用，返回完整出处与核对提示 |
| GET | `/api/legal/topics`、`/source-types` | `rule:read` | 字典 |
| GET | `/api/legal/official-templates` | `template:read` | 示范文本库，默认排除已废止 |
| GET | `/api/legal/official-templates/industry` | `template:read` | 行业专用文本与获取部门 |
| GET | `/api/legal/notices` | `rule:read` | 固定提示文案 |
| POST | `/api/legal/contracts/{id}/baseline-compare` | `review:trigger` | 执行比对并保存 |
| GET | `/api/legal/contracts/{id}/baseline-compare` | `contract:read` | 读取已保存结果 |

## 四、引用核对提示

引用接口始终返回提示列表，前端不得省略：

1. 国家法律法规数据库电子文本与标准文本不一致时，以标准文本为准，引用前需核对或下载公报 PDF 比对。
2. 司法解释以最高人民法院官网及《最高人民法院公报》刊载文本为准，需核对文号与施行日期。
3. 行政法规、部门规章以国务院政策文件库及国家规章库正式版本为准，注意是否已被修正或废止。
4. 合同示范文本供参照使用，条款可修改补充，不具强制适用效力。

比对基准的合法性说明：依据《民法典》第四百七十条第二款「当事人可以参照各类合同的示范文本订立合同」，并参照法释〔2023〕13号第九条——使用示范文本不排除格式条款规则适用，仍需履行提示说明义务。

## 五、比对规则设计

基准规则分四类，与差异类型一一对应：

| 规则类型 | 差异类型 | 语义 |
|---|---|---|
| `REQUIRED` | `MISSING` | 示范文本要求的必备条款缺失 |
| `EQUALITY` | `UNEQUAL` | 权利义务明显不对等 |
| `SEAL` | `DEVIATED` | 签章、份数等要素偏离示范表述 |
| `HIGHLIGHT` | `UNMARKED` | 免责、限责、违约金上限等重点条款未显著标识 |

基准优先级：合同当前版本引用的模板所绑定的示范文本 → 按合同类型匹配的通用示范文本。规则执行复用 `RuleEngine`（`regex`、`absent`、`missing`、`pct`、`num`），结果可复核、可解释；同一版本重复比对覆盖旧结果。

## 六、前端入口

- 侧边栏「法律依据库」（`/legal`）：来源目录、条文检索与正式引用、示范文本库三个页签，页脚固定展示核对提示。
- 合同详情「示范文本比对」页签：展示基准信息、GF 编号、效力状态、差异清单与依据；支持重新比对。
- 模板库：列表展示示范文本依据与 GF 编号，新建模板可关联示范文本作为比对基准。
- 系统管理 → 条款规则库：规则表单新增依据主题、来源链接、法律依据，列表展示依据并可跳转核对原文。来源链接仅允许 `flk.npc.gov.cn`、`court.gov.cn`、`gov.cn`、`htsfwb.samr.gov.cn`、`samr.gov.cn`。

## 七、已知边界

- 条文为审查所需的摘录，不是全文；正式引用一律以官方原文为准。
- AI 语义审查在模型不可用时降级为规则审查，报告中标注「语义分析未完成」；比对结果不受此影响，全部来自确定性规则。
- 历史审查记录的风险项依据为空，属升级前数据；重新预审后按当前规则库写入依据快照。
