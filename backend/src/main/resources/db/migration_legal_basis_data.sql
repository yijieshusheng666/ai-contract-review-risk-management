-- ============================================================
-- 增量数据迁移：为已有库中的规则与模板补充法律依据与示范文本基准关联
-- 不删除业务数据，仅更新规则库与模板的扩展字段
-- 执行顺序：migration_legal_basis.sql（结构）-> 本文件（数据）-> data_legal.sql（条文与示范文本）
-- ============================================================
USE ai_clm;
SET NAMES utf8mb4;

-- ---------- 条款规则：补充法律依据 ----------
UPDATE clause_rule SET legal_basis = '《民法典》第五百八十五条第二款；法释〔2023〕13号第六十五条（超过损失30%一般可认定过分高于损失）',
       basis_topic = 'LIQUIDATED_DAMAGES', source_url = 'https://flk.npc.gov.cn/' WHERE id = 1;
UPDATE clause_rule SET legal_basis = '《民法典》第四百七十条第一款第（八）项',
       basis_topic = 'VALIDITY', source_url = 'https://flk.npc.gov.cn/' WHERE id = 2;
UPDATE clause_rule SET legal_basis = '《民事诉讼法》第三十五条（协议管辖）；《民法典》第四百七十条',
       basis_topic = 'VALIDITY', source_url = 'https://flk.npc.gov.cn/' WHERE id = 3;
UPDATE clause_rule SET legal_basis = '《仲裁法》第十六条（仲裁协议要件）；《民事诉讼法》涉外编关于承认与执行外国仲裁裁决的规定',
       basis_topic = 'VALIDITY', source_url = 'https://flk.npc.gov.cn/' WHERE id = 4;
UPDATE clause_rule SET legal_basis = '《民法典》第五百二十六条（先履行抗辩权）、第五百二十七条（不安抗辩权）',
       basis_topic = 'PERFORMANCE', source_url = 'https://flk.npc.gov.cn/' WHERE id = 5;
UPDATE clause_rule SET legal_basis = '《民法典》第五百一十一条第（四）项（履行期限不明确时的确定规则）',
       basis_topic = 'PERFORMANCE', source_url = 'https://flk.npc.gov.cn/' WHERE id = 6;
UPDATE clause_rule SET legal_basis = '《民法典》第五百零九条第二款（保密等附随义务）、第五百零一条（缔约过程保密义务）',
       basis_topic = 'PERFORMANCE', source_url = 'https://flk.npc.gov.cn/' WHERE id = 7;
UPDATE clause_rule SET legal_basis = '《民法典》第八百五十九条（委托开发成果归属）、第八百六十三条（技术转让与许可）；《著作权法》第十九条（委托作品归属）',
       basis_topic = 'VALIDITY', source_url = 'https://flk.npc.gov.cn/' WHERE id = 8;
UPDATE clause_rule SET legal_basis = '《民法典》第五百九十条（不可抗力免责与通知证明义务）、第一百八十条',
       basis_topic = 'FORCE_MAJEURE', source_url = 'https://flk.npc.gov.cn/' WHERE id = 9;
UPDATE clause_rule SET legal_basis = '《民法典》第五百八十四条（可预见规则）、第五百八十五条第二款',
       basis_topic = 'LIQUIDATED_DAMAGES', source_url = 'https://flk.npc.gov.cn/' WHERE id = 10;
UPDATE clause_rule SET legal_basis = '《民法典》第四百九十七条第（二）（三）项；法释〔2023〕13号第十条（提示与说明义务）',
       basis_topic = 'FORM_CLAUSE', source_url = 'https://flk.npc.gov.cn/' WHERE id = 11;
UPDATE clause_rule SET legal_basis = '《民法典》第五百一十条、第五百一十一条第（一）项（质量要求不明确时的确定规则）',
       basis_topic = 'CONTRACT_INTERPRETATION', source_url = 'https://flk.npc.gov.cn/' WHERE id = 12;
UPDATE clause_rule SET legal_basis = '《民法典》第四百七十条第一款第（五）项、第五百一十一条第（二）项',
       basis_topic = 'VALIDITY', source_url = 'https://flk.npc.gov.cn/' WHERE id = 13;
UPDATE clause_rule SET legal_basis = '《民法典》第五百八十五条第二款；法释〔2023〕13号第六十五条',
       basis_topic = 'LIQUIDATED_DAMAGES', source_url = 'https://flk.npc.gov.cn/' WHERE id = 14;
UPDATE clause_rule SET legal_basis = '《民法典》第四百九十七条第（二）项；《合同行政监督管理办法》第七条、第八条',
       basis_topic = 'FORM_CLAUSE', source_url = 'https://flk.npc.gov.cn/' WHERE id = 15;
UPDATE clause_rule SET legal_basis = '《民法典》第四百六十六条、第四百九十八条；法释〔2023〕13号第一条',
       basis_topic = 'CONTRACT_INTERPRETATION', source_url = 'https://flk.npc.gov.cn/' WHERE id = 16;

-- ---------- 模板：关联全国合同示范文本库条目 ----------
UPDATE template SET official_template_id = 1, official_name = '工业品买卖合同（示范文本）',
       gf_no = 'GF—2000—0101', official_url = 'https://htsfwb.samr.gov.cn/', baseline_flag = 1
 WHERE id IN (1, 2);
UPDATE template SET official_template_id = 7, official_name = '承揽合同（示范文本）',
       gf_no = 'GF—2000—0303', official_url = 'https://htsfwb.samr.gov.cn/', baseline_flag = 1
 WHERE id IN (3, 4);
UPDATE template SET official_template_id = 3, official_name = '城镇房屋租赁合同（示范文本）',
       gf_no = 'GF—2025—2614', official_url = 'https://htsfwb.samr.gov.cn/', baseline_flag = 1
 WHERE id = 5;
UPDATE template SET official_template_id = 4, official_name = '委托合同（示范文本）',
       gf_no = 'GF—2025—1001', official_url = 'https://htsfwb.samr.gov.cn/', baseline_flag = 1
 WHERE id IN (6, 7);
