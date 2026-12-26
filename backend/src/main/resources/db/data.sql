-- ============================================================
-- 初始化数据：组织账号、角色权限、相对方、模板、条款风险规则、审批路由、系统配置
-- 演示账号统一密码：123456（登录密码与敏感操作密码相同）
-- 注意：法律依据知识库（来源、条文、示范文本、比对基准）在 data_legal.sql 中，
--       全量初始化须按 schema.sql -> data.sql -> data_legal.sql 顺序执行
-- ============================================================
USE ai_clm;
SET NAMES utf8mb4;

-- ---------- 部门树 ----------
INSERT INTO sys_dept (id, name, parent_id, sort_no) VALUES
(1, '总公司', NULL, 1),
(2, '销售部', 1, 2),
(3, '采购部', 1, 3),
(4, '法务部', 1, 4),
(5, '财务部', 1, 5),
(6, '信息部', 1, 6);

-- ---------- 角色模板（权限依据需求文档表 2-2） ----------
INSERT INTO sys_role (id, code, name, data_scope, permissions, remark) VALUES
(1, 'CONTRACT_OPERATOR', '合同经办人', 'SELF',
 'contract:draft:write,contract:read,review:trigger,review:read,approval:read,seal:read,seal:write,performance:read,report:read,template:read,archive:write,change:write,export:write,notify:read',
 '业务部门，发起合同并跟踪进度'),
(2, 'DEPT_HEAD', '部门负责人', 'DEPT',
 'contract:draft:write,contract:read,review:read,approval:read,approval:write,seal:read,performance:read,report:read,template:read,export:write,notify:read',
 '业务部门，审核商务条款与预算归属'),
(3, 'LEGAL_REVIEWER', '法务审核员', 'ALL',
 'contract:read,review:trigger,review:read,risk:review:write,review:pass:write,contract:content:write,approval:read,approval:write,seal:read,performance:read,rule:read,report:read,template:read,export:write,notify:read',
 '法务部，复核 AI 审查结论'),
(4, 'LEGAL_DIRECTOR', '法务主管', 'ALL',
 'contract:read,review:trigger,review:read,risk:review:write,review:pass:write,contract:content:write,approval:read,approval:write,seal:read,performance:read,rule:read,rule:write,report:read,template:read,template:write,export:write,notify:read',
 '法务部，终审高风险与大额合同、维护规则库'),
(5, 'FINANCE', '财务人员', 'ALL',
 'contract:read,performance:read,performance:write,report:read,export:write,notify:read',
 '财务部，核对付款条款并登记付款记录'),
(6, 'ADMIN', '系统管理员', 'ALL',
 'org:write,audit:read,rule:read,rule:write,config:write,route:write,template:read,template:write,performance:read,report:read,notify:read,alert:scan',
 '信息部，全量配置权限，不含合同内容修改权'),
(7, 'LEADER', '分管领导', 'ALL',
 'contract:read,approval:read,approval:write,performance:read,report:read,export:write,notify:read',
 '审批路由要求二百万元以上合同增加分管领导，角色表未定义该角色，按最小权限补充');

UPDATE sys_role
SET permissions = CONCAT(permissions, ',chat:read,chat:write')
WHERE code IN ('LEGAL_DIRECTOR', 'LEGAL_REVIEWER', 'CONTRACT_OPERATOR', 'ADMIN')
  AND permissions NOT LIKE '%chat:read%';

-- ---------- 账号（密码 123456 的 BCrypt 哈希） ----------
INSERT INTO sys_user (id, username, password, operation_password, real_name, dept_id, post, email, status) VALUES
(1, 'operator1', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '张伟', 2, '销售经理', 'zhangwei@aiclm.com', 'ENABLED'),
(2, 'operator2', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '李娜', 3, '采购专员', 'lina@aiclm.com', 'ENABLED'),
(3, 'depthead_sales', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '王强', 2, '销售总监', 'wangqiang@aiclm.com', 'ENABLED'),
(4, 'depthead_purchase', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '赵敏', 3, '采购总监', 'zhaomin@aiclm.com', 'ENABLED'),
(5, 'legal1', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '陈静', 4, '法务审核员', 'chenjing@aiclm.com', 'ENABLED'),
(6, 'legal2', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '刘洋', 4, '法务审核员', 'liuyang@aiclm.com', 'ENABLED'),
(7, 'legal_head', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '周明', 4, '法务主管', 'zhouming@aiclm.com', 'ENABLED'),
(8, 'finance', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '吴芳', 5, '财务专员', 'wufang@aiclm.com', 'ENABLED'),
(9, 'admin', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '系统管理员', 6, '系统管理员', 'admin@aiclm.com', 'ENABLED'),
(10, 'leader', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '$2b$10$MhQtKO3kHMortAFBhJzjt.VSMx9kBvvNFzsBhN7Tw5JiNGDV9Kvme', '孙立', 1, '分管领导', 'sunli@aiclm.com', 'ENABLED');

INSERT INTO sys_user_role (user_id, role_id) VALUES
(1, 1), (2, 1), (3, 2), (4, 2), (5, 3), (6, 3), (7, 4), (8, 5), (9, 6), (10, 7);

-- ---------- 相对方主数据 ----------
INSERT INTO party (id, name, credit_code, contact, blacklist_flag) VALUES
(1, '上海云帆信息技术有限公司', '91310115MA1K3X8X2B', '赵磊', 0),
(2, '深圳华瑞供应链管理有限公司', '91440300MA5F2Y7C1D', '刘婷', 0),
(3, '北京智达软件有限公司', '91110108MA01X9K45K', '孙浩', 0),
(4, '广州远航贸易有限公司', '91440101MA59T3H87K', '郑伟', 1);

-- ---------- 合同模板 ----------
-- official_template_id 指向全国合同示范文本库条目：模板正文参照官方示范文本起草，
-- 依据《民法典》第四百七十条第二款作为合法比对基准
INSERT INTO template (id, name, category, version, content, placeholders, applicable_scope, status,
                      official_template_id, official_name, gf_no, official_url, baseline_flag, created_by) VALUES
(1, '采购合同模板', 'PURCHASE', 1,
'采购合同

合同编号：{{合同编号}}
签订日期：{{签订日期}}

甲方（采购方）：{{甲方名称}}
乙方（供应方）：{{相对方名称}}
乙方联系人：{{相对方联系人}}

第一条 标的与规格
乙方向甲方供应{{标的}}，具体规格与数量以附件清单为准。

第二条 合同金额
本合同总金额为人民币{{合同金额}}元（含税）。

第三条 付款方式
{{付款方式}}
付款节点：{{付款计划}}

第四条 交付与验收
交付批次与日期：{{交付计划}}
验收标准：{{验收计划}}

第五条 履行期限
本合同履行期限自{{履行起始日}}起至{{履行终止日}}止。

第六条 保密条款
双方应对本合同履行过程中知悉的商业秘密予以保密，保密期限为{{保密期限}}。

第七条 知识产权
本合同项下交付物的知识产权归甲方所有。

第八条 违约责任
乙方逾期交付的，应按日支付合同总额{{逾期违约金比例}}的违约金，违约金累计不超过合同总额的{{违约金上限比例}}。

第九条 不可抗力
因不可抗力导致本合同无法履行的，双方互不承担违约责任，并应及时通知对方。

第十条 争议解决
因本合同发生的争议，双方应协商解决；协商不成的，提交{{争议解决方式}}处理。

第十一条 生效
本合同自双方签字盖章之日起生效，一式两份，双方各执一份。',
'["合同编号","签订日期","甲方名称","相对方名称","相对方联系人","标的","合同金额","付款方式","付款计划","交付计划","验收计划","履行起始日","履行终止日","保密期限","逾期违约金比例","违约金上限比例","争议解决方式"]',
'全公司采购业务', 'ENABLED', 1, '工业品买卖合同（示范文本）', 'GF—2000—0101', 'https://htsfwb.samr.gov.cn/', 1, 9),

(2, '销售合同模板', 'SALES', 1,
'销售合同

合同编号：{{合同编号}}
签订日期：{{签订日期}}

甲方（销售方）：{{甲方名称}}
乙方（购买方）：{{相对方名称}}
乙方联系人：{{相对方联系人}}

第一条 标的与规格
甲方向乙方销售{{标的}}，具体规格与数量以附件清单为准。

第二条 合同金额
本合同总金额为人民币{{合同金额}}元（含税）。

第三条 付款方式
{{付款方式}}
付款节点：{{付款计划}}

第四条 交付与验收
交付批次与日期：{{交付计划}}
验收标准：{{验收计划}}

第五条 履行期限
本合同履行期限自{{履行起始日}}起至{{履行终止日}}止。

第六条 保密条款
双方应对本合同履行过程中知悉的商业秘密予以保密，保密期限为{{保密期限}}。

第七条 知识产权
本合同项下产品的知识产权归甲方所有。

第八条 违约责任
乙方逾期付款的，应按日支付合同总额{{逾期违约金比例}}的违约金，违约金累计不超过合同总额的{{违约金上限比例}}。

第九条 不可抗力
因不可抗力导致本合同无法履行的，双方互不承担违约责任。

第十条 争议解决
因本合同发生的争议，双方应协商解决；协商不成的，提交{{争议解决方式}}处理。

第十一条 生效
本合同自双方签字盖章之日起生效。',
'["合同编号","签订日期","甲方名称","相对方名称","相对方联系人","标的","合同金额","付款方式","付款计划","交付计划","验收计划","履行起始日","履行终止日","保密期限","逾期违约金比例","违约金上限比例","争议解决方式"]',
'全公司销售业务', 'ENABLED', 1, '工业品买卖合同（示范文本）', 'GF—2000—0101', 'https://htsfwb.samr.gov.cn/', 1, 9),

(3, '技术服务合同模板', 'SERVICE', 1,
'技术服务合同

合同编号：{{合同编号}}
签订日期：{{签订日期}}

甲方（委托方）：{{甲方名称}}
乙方（服务方）：{{相对方名称}}
乙方联系人：{{相对方联系人}}

第一条 服务内容
乙方为甲方提供{{标的}}技术服务。

第二条 合同金额
本合同总金额为人民币{{合同金额}}元（含税）。

第三条 付款方式
{{付款方式}}
付款节点：{{付款计划}}

第四条 交付与验收
交付批次与日期：{{交付计划}}
验收标准：{{验收计划}}

第五条 履行期限
本合同履行期限自{{履行起始日}}起至{{履行终止日}}止。

第六条 保密条款
双方应对技术资料与商业秘密予以保密，保密期限为{{保密期限}}。

第七条 知识产权
服务过程中产生的知识产权归甲方所有。

第八条 违约责任
乙方逾期交付的，应按日支付合同总额{{逾期违约金比例}}的违约金，违约金累计不超过合同总额的{{违约金上限比例}}。

第九条 不可抗力
因不可抗力导致本合同无法履行的，双方互不承担违约责任。

第十条 争议解决
因本合同发生的争议，双方应协商解决；协商不成的，提交{{争议解决方式}}处理。',
'["合同编号","签订日期","甲方名称","相对方名称","相对方联系人","标的","合同金额","付款方式","付款计划","交付计划","验收计划","履行起始日","履行终止日","保密期限","逾期违约金比例","违约金上限比例","争议解决方式"]',
'全公司技术服务业务', 'DISABLED', 7, '承揽合同（示范文本）', 'GF—2000—0303', 'https://htsfwb.samr.gov.cn/', 1, 9),

(4, '技术服务合同模板', 'SERVICE', 2,
'技术服务合同

合同编号：{{合同编号}}
签订日期：{{签订日期}}

甲方（委托方）：{{甲方名称}}
乙方（服务方）：{{相对方名称}}
乙方联系人：{{相对方联系人}}

第一条 服务内容
乙方为甲方提供{{标的}}技术服务。

第二条 合同金额
本合同总金额为人民币{{合同金额}}元（含税）。

第三条 付款方式
{{付款方式}}
付款节点：{{付款计划}}

第四条 交付与验收
交付批次与日期：{{交付计划}}
验收标准：{{验收计划}}

第五条 履行期限
本合同履行期限自{{履行起始日}}起至{{履行终止日}}止。

第六条 保密条款
双方应对技术资料与商业秘密予以保密，保密期限为{{保密期限}}。

第七条 知识产权
服务过程中产生的知识产权归甲方所有。

第八条 违约责任
乙方逾期交付的，应按日支付合同总额{{逾期违约金比例}}的违约金，违约金累计不超过合同总额的{{违约金上限比例}}。

第九条 服务水平与考核
乙方应保证服务可用性不低于{{服务水平}}，未达标时甲方有权要求整改。

第十条 不可抗力
因不可抗力导致本合同无法履行的，双方互不承担违约责任。

第十一条 争议解决
因本合同发生的争议，双方应协商解决；协商不成的，提交{{争议解决方式}}处理。

第十二条 生效
本合同自双方签字盖章之日起生效。',
'["合同编号","签订日期","甲方名称","相对方名称","相对方联系人","标的","合同金额","付款方式","付款计划","交付计划","验收计划","履行起始日","履行终止日","保密期限","逾期违约金比例","违约金上限比例","服务水平","争议解决方式"]',
'全公司技术服务业务', 'ENABLED', 7, '承揽合同（示范文本）', 'GF—2000—0303', 'https://htsfwb.samr.gov.cn/', 1, 9),

(5, '房屋租赁合同模板', 'LEASE', 1,
'房屋租赁合同

合同编号：{{合同编号}}
签订日期：{{签订日期}}

甲方（出租方）：{{甲方名称}}
乙方（承租方）：{{相对方名称}}
乙方联系人：{{相对方联系人}}

第一条 租赁标的
甲方将{{标的}}出租给乙方使用。

第二条 合同金额
本合同租金总额为人民币{{合同金额}}元（含税）。

第三条 付款方式
{{付款方式}}
付款节点：{{付款计划}}

第四条 交付与验收
交付批次与日期：{{交付计划}}
验收标准：{{验收计划}}

第五条 履行期限
租赁期限自{{履行起始日}}起至{{履行终止日}}止。

第六条 保密条款
双方应对租赁相关的商业信息予以保密，保密期限为{{保密期限}}。

第七条 违约责任
乙方逾期支付租金的，应按日支付合同总额{{逾期违约金比例}}的违约金，违约金累计不超过合同总额的{{违约金上限比例}}。

第八条 不可抗力
因不可抗力导致本合同无法履行的，双方互不承担违约责任。

第九条 争议解决
因本合同发生的争议，双方应协商解决；协商不成的，提交{{争议解决方式}}处理。',
'["合同编号","签订日期","甲方名称","相对方名称","相对方联系人","标的","合同金额","付款方式","付款计划","交付计划","验收计划","履行起始日","履行终止日","保密期限","逾期违约金比例","违约金上限比例","争议解决方式"]',
'行政与办公场地租赁', 'ENABLED', 3, '城镇房屋租赁合同（示范文本）', 'GF—2025—2614', 'https://htsfwb.samr.gov.cn/', 1, 9),

(6, '保密协议模板', 'CONFIDENTIAL', 1,
'保密协议

合同编号：{{合同编号}}
签订日期：{{签订日期}}

甲方：{{甲方名称}}
乙方：{{相对方名称}}
乙方联系人：{{相对方联系人}}

第一条 保密信息范围
双方互为披露方的保密信息包括{{标的}}相关的技术资料、经营数据与客户信息。

第二条 保密期限
保密期限为{{保密期限}}。

第三条 保密义务
接收方不得向第三方披露保密信息，不得用于本合同以外的目的。

第四条 违约责任
违反保密义务的，应支付合同总额{{逾期违约金比例}}的违约金，违约金累计不超过合同总额的{{违约金上限比例}}。

第五条 争议解决
因本协议发生的争议，双方应协商解决；协商不成的，提交{{争议解决方式}}处理。',
'["合同编号","签订日期","甲方名称","相对方名称","相对方联系人","标的","保密期限","逾期违约金比例","违约金上限比例","争议解决方式"]',
'全公司对外合作保密', 'ENABLED', 4, '委托合同（示范文本）', 'GF—2025—1001', 'https://htsfwb.samr.gov.cn/', 1, 9),

(7, '劳务合同模板', 'LABOR', 1,
'劳务合同

合同编号：{{合同编号}}
签订日期：{{签订日期}}

甲方（用工方）：{{甲方名称}}
乙方（提供劳务方）：{{相对方名称}}
乙方联系人：{{相对方联系人}}

第一条 劳务内容
乙方为甲方提供{{标的}}劳务服务。

第二条 合同金额
本合同劳务报酬总额为人民币{{合同金额}}元（含税）。

第三条 付款方式
{{付款方式}}
付款节点：{{付款计划}}

第四条 交付与验收
交付批次与日期：{{交付计划}}
验收标准：{{验收计划}}

第五条 履行期限
劳务期限自{{履行起始日}}起至{{履行终止日}}止。

第六条 保密条款
乙方应对甲方的商业秘密予以保密，保密期限为{{保密期限}}。

第七条 违约责任
乙方未按约定提供劳务的，应按日支付合同总额{{逾期违约金比例}}的违约金，违约金累计不超过合同总额的{{违约金上限比例}}。

第八条 争议解决
因本合同发生的争议，双方应协商解决；协商不成的，提交{{争议解决方式}}处理。',
'["合同编号","签订日期","甲方名称","相对方名称","相对方联系人","标的","合同金额","付款方式","付款计划","交付计划","验收计划","履行起始日","履行终止日","保密期限","逾期违约金比例","违约金上限比例","争议解决方式"]',
'全公司劳务用工', 'ENABLED', 4, '委托合同（示范文本）', 'GF—2025—1001', 'https://htsfwb.samr.gov.cn/', 1, 9);

-- ---------- 条款风险规则库 ----------
-- 触发条件表达式语法：条件以 && 连接，支持 regex(正则)、pct(op,阈值[,锚点正则])、
-- num(op,阈值,锚点正则)、absent(正则)、missing()；锚点正则中 {{NUM}} 代表数值占位
-- legal_basis 为法条依据，basis_topic 对应 legal_provision.topic，source_url 为官方来源链接
INSERT INTO clause_rule (id, rule_name, clause_type, trigger_expr, risk_level, risk_desc, suggestion, match_mode,
                         legal_basis, basis_topic, source_url, enabled) VALUES
(1, '违约金比例高于合同总额30%', 'LIABILITY', 'pct(gt,30,(?:违约金[^。；]{0,30}?{{NUM}}|{{NUM}}[^。；]{0,20}?违约金))', 'HIGH',
 '违约金比例超过合同总额30%，可能导致重大经济损失', '建议将违约金比例调整为合同总额的10%至20%，并明确违约责任上限',
 'RULE', '《民法典》第五百八十五条第二款；法释〔2023〕13号第六十五条（超过损失30%一般可认定过分高于损失）',
 'LIQUIDATED_DAMAGES', 'https://flk.npc.gov.cn/', 1),
(2, '缺少争议解决条款', 'DISPUTE', 'missing()', 'MEDIUM',
 '合同未约定争议解决方式，发生纠纷时管辖不明', '建议补充争议解决条款，明确协商、诉讼或仲裁方式及管辖地',
 'RULE', '《民法典》第四百七十条第一款第（八）项',
 'VALIDITY', 'https://flk.npc.gov.cn/', 1),
(3, '争议由对方所在地管辖', 'DISPUTE', 'regex(对方所在地|乙方所在地|供方所在地|卖方所在地)', 'MEDIUM',
 '争议管辖地约定为对方所在地，维权成本与难度上升', '建议约定由甲方所在地人民法院管辖或选择中立仲裁机构',
 'RULE', '《民事诉讼法》第三十五条（协议管辖）；《民法典》第四百七十条',
 'VALIDITY', 'https://flk.npc.gov.cn/', 1),
(4, '约定境外仲裁机构', 'DISPUTE', 'regex(境外仲裁|外国仲裁|新加坡国际仲裁中心|香港国际仲裁中心)', 'HIGH',
 '约定境外仲裁机构，程序成本高且裁决执行存在不确定性', '建议改为境内仲裁机构或甲方所在地人民法院管辖',
 'RULE', '《仲裁法》第十六条（仲裁协议要件）；《民事诉讼法》涉外编关于承认与执行外国仲裁裁决的规定',
 'VALIDITY', 'https://flk.npc.gov.cn/', 1),
(5, '预付款比例超过70%', 'PRICE', 'pct(gt,70,(?:预付款|首付款)[^。；]{0,20}?{{NUM}})', 'MEDIUM',
 '预付款比例过高，资金占用与对方违约风险集中于我方', '建议将预付款比例控制在30%以内，并与交付进度挂钩',
 'RULE', '《民法典》第五百二十六条（先履行抗辩权）、第五百二十七条（不安抗辩权）',
 'PERFORMANCE', 'https://flk.npc.gov.cn/', 1),
(6, '付款账期超过90天', 'PRICE', 'num(gt,90,验收合格后\s*{{NUM}}\s*个?日)', 'MEDIUM',
 '付款账期超过90天，存在资金回收风险', '建议将付款账期缩短至60日以内，并约定逾期付款利息',
 'RULE', '《民法典》第五百一十一条第（四）项（履行期限不明确时的确定规则）',
 'PERFORMANCE', 'https://flk.npc.gov.cn/', 1),
(7, '缺少保密期限约定', 'CONFIDENTIALITY', 'absent(保密期限|保密期|保密义务[^。]{0,10}年)', 'MEDIUM',
 '保密条款未约定保密期限，保密义务范围与存续时间不清', '建议明确保密期限，如合同终止后三至五年',
 'RULE', '《民法典》第五百零九条第二款（保密等附随义务）、第五百零一条（缔约过程保密义务）',
 'PERFORMANCE', 'https://flk.npc.gov.cn/', 1),
(8, '知识产权归属对方', 'IP', 'regex(知识产权[^。]{0,20}(?:归|属于)(?:乙方|供方|卖方|服务方))', 'HIGH',
 '知识产权约定归属对方，可能导致我方使用受限并承担侵权风险', '建议约定知识产权归甲方所有，或至少约定甲方享有永久免费使用许可',
 'RULE', '《民法典》第八百五十九条（委托开发成果归属）、第八百六十三条（技术转让与许可）；《著作权法》第十九条（委托作品归属）',
 'VALIDITY', 'https://flk.npc.gov.cn/', 1),
(9, '缺少不可抗力条款', 'FORCE_MAJEURE', 'missing()', 'LOW',
 '合同缺少不可抗力条款，突发情形下责任划分不明', '建议补充不可抗力条款，明确通知义务与免责范围',
 'RULE', '《民法典》第五百九十条（不可抗力免责与通知证明义务）、第一百八十条',
 'FORCE_MAJEURE', 'https://flk.npc.gov.cn/', 1),
(10, '违约金未设置上限', 'LIABILITY', 'absent(上限|最高不超过|累计不超过)', 'MEDIUM',
 '违约责任未设置上限，赔偿责任可能被无限放大', '建议约定违约金或赔偿总额上限，如不超过合同总额的20%',
 'RULE', '《民法典》第五百八十四条（可预见规则）、第五百八十五条第二款',
 'LIQUIDATED_DAMAGES', 'https://flk.npc.gov.cn/', 1),
(11, '甲方单方解除权不对等', 'TERM', 'regex(甲方有权单方解除|甲方可随时解除|甲方有权随时终止)', 'MEDIUM',
 '仅约定甲方单方解除权，权利义务不对等，可能被认定为格式条款', '建议约定双方对等的解除条件与通知期限',
 'RULE', '《民法典》第四百九十七条第（二）（三）项；法释〔2023〕13号第十条（提示与说明义务）',
 'FORM_CLAUSE', 'https://flk.npc.gov.cn/', 1),
(12, '缺少验收标准', 'SUBJECT', 'absent(验收标准|验收合格标准|验收方式)', 'LOW',
 '交付条款未明确验收标准，验收争议风险较高', '建议补充验收标准、验收流程与异议期限',
 'RULE', '《民法典》第五百一十条、第五百一十一条第（一）项（质量要求不明确时的确定规则）',
 'CONTRACT_INTERPRETATION', 'https://flk.npc.gov.cn/', 1),
(13, '缺少价款与付款条款', 'PRICE', 'missing()', 'HIGH',
 '合同缺少价款与付款条款，报酬主张缺乏依据', '建议补充合同金额、付款方式与付款节点',
 'RULE', '《民法典》第四百七十条第一款第（五）项、第五百一十一条第（二）项',
 'VALIDITY', 'https://flk.npc.gov.cn/', 1),
(14, '逾期付款日利率超过万分之五', 'LIABILITY', 'num(gt,0.05,逾期付款[^。；]{0,20}?{{NUM}})', 'MEDIUM',
 '逾期付款日利率超过万分之五，违约成本过高', '建议将逾期付款日利率调整为万分之三至万分之五',
 'RULE', '《民法典》第五百八十五条第二款；法释〔2023〕13号第六十五条',
 'LIQUIDATED_DAMAGES', 'https://flk.npc.gov.cn/', 1),
(15, '责任分配失衡（语义）', 'ANY', 'semantic()', 'HIGH',
 '条款仅约定我方义务而未约定对方对等义务，责任分配严重失衡', '建议补充对方的对等义务与违约责任，使双方责任对等',
 'SEMANTIC', '《民法典》第四百九十七条第（二）项；《合同行政监督管理办法》第七条、第八条',
 'FORM_CLAUSE', 'https://flk.npc.gov.cn/', 1),
(16, '条款表述存在歧义（语义）', 'ANY', 'semantic()', 'LOW',
 '条款表述存在歧义，可能引发解释争议', '建议明确表述口径，避免使用模糊限定词',
 'SEMANTIC', '《民法典》第四百六十六条、第四百九十八条；法释〔2023〕13号第一条',
 'CONTRACT_INTERPRETATION', 'https://flk.npc.gov.cn/', 1);

-- ---------- 审批路由规则（依据需求文档三、3 默认规则） ----------
INSERT INTO approval_route (id, name, priority, conditions, nodes, enabled) VALUES
(1, '二百万元以上合同审批链', 1,
 '{"types":[],"amountMin":2000000,"amountMax":null,"riskLevels":[]}',
 '[{"seq":1,"nodeName":"部门负责人","approverRole":"DEPT_HEAD","mode":"SERIAL"},{"seq":2,"nodeName":"法务审核员","approverRole":"LEGAL_REVIEWER","mode":"SERIAL"},{"seq":3,"nodeName":"法务主管","approverRole":"LEGAL_DIRECTOR","mode":"SERIAL"},{"seq":4,"nodeName":"分管领导","approverRole":"LEADER","mode":"SERIAL"}]',
 1),
(2, '五十万至二百万元合同审批链', 2,
 '{"types":[],"amountMin":500000,"amountMax":2000000,"riskLevels":[]}',
 '[{"seq":1,"nodeName":"部门负责人","approverRole":"DEPT_HEAD","mode":"SERIAL"},{"seq":2,"nodeName":"法务审核员","approverRole":"LEGAL_REVIEWER","mode":"SERIAL"},{"seq":3,"nodeName":"法务主管","approverRole":"LEGAL_DIRECTOR","mode":"SERIAL"}]',
 1),
(3, '五十万元以下且无高风险合同审批链', 3,
 '{"types":[],"amountMin":null,"amountMax":500000,"riskLevels":["NONE","LOW","MEDIUM"]}',
 '[{"seq":1,"nodeName":"部门负责人","approverRole":"DEPT_HEAD","mode":"SERIAL"},{"seq":2,"nodeName":"法务审核员","approverRole":"LEGAL_REVIEWER","mode":"SERIAL"}]',
 1),
(4, '存在高风险项合同审批链', 4,
 '{"types":[],"amountMin":null,"amountMax":null,"riskLevels":["HIGH"]}',
 '[{"seq":1,"nodeName":"部门负责人","approverRole":"DEPT_HEAD","mode":"SERIAL"},{"seq":2,"nodeName":"法务审核员","approverRole":"LEGAL_REVIEWER","mode":"SERIAL"},{"seq":3,"nodeName":"法务主管","approverRole":"LEGAL_DIRECTOR","mode":"SERIAL"}]',
 1);

-- ---------- 系统配置（阈值外置，管理员可调整） ----------
INSERT INTO sys_config (config_key, config_value, description) VALUES
('company.name', '示例科技有限公司', '我方主体名称，用于合同正文渲染'),
('fast_channel.enabled', 'false', '快速通道开关：全部低风险且金额低于阈值时可直接进入审批'),
('fast_channel.amount_threshold', '500000', '快速通道金额阈值（元）'),
('performance.grace_days', '15', '履约节点逾期宽限期（天），超期升级至法务'),
('approval.timeout_hours', '48', '审批节点停留超时提醒时限（小时）'),
('approval.escalate_hours', '96', '审批节点升级至上级时限（小时）'),
('export.max_rows', '1000', '单次导出条数上限'),
('alert.channels', 'INNER,EMAIL', '默认预警渠道'),
('alert.sms_enabled', 'false', '短信渠道开关（重要节点可配置短信）'),
('alert.retry_max', '3', '消息推送失败重试次数'),
('login.max_fail', '5', '连续登录失败锁定阈值'),
('login.lock_minutes', '30', '账号锁定时长（分钟）'),
('session.idle_minutes', '30', '会话空闲失效时长（分钟）'),
('review.max_retry', '2', 'AI 预审失败允许重试次数');
