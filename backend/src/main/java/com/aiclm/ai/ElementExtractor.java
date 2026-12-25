package com.aiclm.ai;

import com.aiclm.common.Consts;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 要素抽取（规则侧）：主体、标的、金额、付款方式、违约责任、争议解决
 * 模型可用时由模型补充语义要素，规则侧结果保持确定性
 */
@Component
public class ElementExtractor {

    private static final Pattern SUBJECT = Pattern.compile(
            "(?:甲方|乙方|委托方|受托方|买方|卖方|出租方|承租方|用工方|服务方|采购方|供应方)"
                    + "(?:[（(][^）)]*[）)])?[：:]\\s*([^\\n，。；]{2,60})");
    private static final Pattern OBJECT = Pattern.compile(
            "(?:标的|采购内容|服务内容|租赁标的|劳务内容|货物名称)(?:与规格|范围)?[：:]\\s*([^\\n。；]{2,120})");
    private static final Pattern AMOUNT = Pattern.compile(
            "(?:合同总金额|总金额|合同金额|租金总额|劳务报酬总额|价款|总价)[^0-9\\n]{0,12}?"
                    + "([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*(万元|元)");
    private static final Pattern PAYMENT_METHOD = Pattern.compile(
            "(?:付款方式|支付方式|结算方式)[：:]\\s*([^\\n。；]{2,120})");

    public record ElementResult(String clauseNo, String elementType, String elementValue, String source) {
    }

    public List<ElementResult> extract(List<ClauseUnit> clauses) {
        List<ElementResult> results = new ArrayList<>();
        for (ClauseUnit clause : clauses) {
            String text = clause.text();
            Matcher subject = SUBJECT.matcher(text);
            while (subject.find()) {
                results.add(new ElementResult(clause.clauseNo(), Consts.ELEMENT_SUBJECT,
                        subject.group(0).trim(), Consts.SOURCE_RULE));
            }
            Matcher amount = AMOUNT.matcher(text);
            while (amount.find()) {
                results.add(new ElementResult(clause.clauseNo(), Consts.ELEMENT_AMOUNT,
                        amount.group(1) + amount.group(2), Consts.SOURCE_RULE));
            }
            Matcher object = OBJECT.matcher(text);
            if (object.find()) {
                results.add(new ElementResult(clause.clauseNo(), Consts.ELEMENT_OBJECT,
                        object.group(1).trim(), Consts.SOURCE_RULE));
            } else if (Consts.CLAUSE_SUBJECT.equals(clause.clauseType())) {
                addSentence(results, clause, Consts.ELEMENT_OBJECT, "标的|供应|提供|出租|销售");
            }
            Matcher payment = PAYMENT_METHOD.matcher(text);
            if (payment.find()) {
                results.add(new ElementResult(clause.clauseNo(), Consts.ELEMENT_PAYMENT_METHOD,
                        payment.group(1).trim(), Consts.SOURCE_RULE));
            } else if (Consts.CLAUSE_PRICE.equals(clause.clauseType())) {
                addSentence(results, clause, Consts.ELEMENT_PAYMENT_METHOD, "付款|支付|结算");
            }
            if (Consts.CLAUSE_LIABILITY.equals(clause.clauseType())) {
                addSentence(results, clause, Consts.ELEMENT_LIABILITY, "违约金|违约责任|赔偿");
            }
            if (Consts.CLAUSE_DISPUTE.equals(clause.clauseType())) {
                addSentence(results, clause, Consts.ELEMENT_DISPUTE, "仲裁|诉讼|管辖|协商");
            }
        }
        return results;
    }

    private void addSentence(List<ElementResult> results, ClauseUnit clause, String type, String keywords) {
        // 去掉条款标题行，仅在正文中抽取要素
        String body = clause.text();
        int lineBreak = body.indexOf('\n');
        if (lineBreak >= 0) {
            body = body.substring(lineBreak + 1);
        }
        for (String sentence : body.split("[。；]")) {
            String trimmed = sentence.trim();
            if (trimmed.length() < 6) {
                continue;
            }
            for (String keyword : keywords.split("\\|")) {
                if (trimmed.contains(keyword)) {
                    String value = trimmed.length() > 150 ? trimmed.substring(0, 150) : trimmed;
                    results.add(new ElementResult(clause.clauseNo(), type, value, Consts.SOURCE_RULE));
                    return;
                }
            }
        }
    }
}
