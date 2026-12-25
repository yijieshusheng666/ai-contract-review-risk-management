package com.aiclm.ai;

import com.aiclm.common.Consts;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 条款类型判定：优先依据条款标题，其次依据正文关键词，判定结果确定可复现
 */
@Component
public class ClauseClassifier {

    private static final List<Map.Entry<String, String>> RULES = List.of(
            Map.entry("违约", Consts.CLAUSE_LIABILITY),
            Map.entry("争议|仲裁|诉讼|管辖", Consts.CLAUSE_DISPUTE),
            Map.entry("保密", Consts.CLAUSE_CONFIDENTIALITY),
            Map.entry("知识产权|著作权|专利|商标", Consts.CLAUSE_IP),
            Map.entry("不可抗力", Consts.CLAUSE_FORCE_MAJEURE),
            Map.entry("付款|价款|金额|结算|价格|报酬|租金", Consts.CLAUSE_PRICE),
            Map.entry("标的|交付|验收|服务内容|租赁标的|劳务内容|货物", Consts.CLAUSE_SUBJECT),
            Map.entry("期限|生效|解除|终止|续约|有效期", Consts.CLAUSE_TERM),
            Map.entry("当事人|主体|定义|签署方|甲方|乙方", Consts.CLAUSE_PARTY));

    public String classify(String clauseNo, String text) {
        String heading = heading(text);
        for (Map.Entry<String, String> rule : RULES) {
            if (matches(heading, rule.getKey())) {
                return rule.getValue();
            }
        }
        for (Map.Entry<String, String> rule : RULES) {
            if (matches(text, rule.getKey())) {
                return rule.getValue();
            }
        }
        return Consts.CLAUSE_OTHER;
    }

    /** 条款标题：首行中“第 X 条”之后的内容 */
    private String heading(String text) {
        String firstLine = text.split("\\n", 2)[0];
        int index = firstLine.indexOf("条");
        return index >= 0 && index + 1 < firstLine.length() ? firstLine.substring(index + 1) : firstLine;
    }

    private boolean matches(String text, String keywords) {
        for (String keyword : keywords.split("\\|")) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
