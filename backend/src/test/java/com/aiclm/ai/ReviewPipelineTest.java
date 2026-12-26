package com.aiclm.ai;

import com.aiclm.common.Consts;
import com.aiclm.entity.ClauseRule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.*;

class ReviewPipelineTest {
    private final ClauseSplitter splitter = new ClauseSplitter(new ClauseClassifier());
    private final RuleEngine engine = new RuleEngine();
    private final ModelOutputValidator validator = new ModelOutputValidator();
    private static final String PENALTY =
            "pct(gt,30,(?:违约金[^。；]{0,30}?{{NUM}}|{{NUM}}[^。；]{0,20}?违约金))";

    @Test
    void articleOffsetsRoundTripEvenWithWindowsLineEndings() {
        StringBuilder original = new StringBuilder("测试合同\r\n");
        IntStream.rangeClosed(1, 20).forEach(i -> original.append("  第 ").append(i).append(" 条 争议解决\r\n协商解决。 \r\n"));
        var clauses = splitter.split(original.toString());
        assertThat(clauses).hasSize(21);
        assertThat(clauses.get(0).clauseNo()).isEqualTo(ClauseUnit.HEAD);
        for (int i = 1; i <= 20; i++) {
            var c = clauses.get(i);
            assertThat(c.clauseNo()).isEqualTo("第 " + i + " 条");
            assertThat(original.substring(c.startOffset(), c.endOffset())).isEqualTo(c.text());
        }
        assertThat(splitter.split("一段\r\n\r\n二段")).hasSize(2);
        assertThat(splitter.split(null)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"违约金35%", "违约金30.01％", "百分之三十五违约金", "违约金百分之三十点零一",
            "违约金百分之31", "违约金5%；另有违约金40%"})
    void detectsHighRisk(String text) {
        engine.validateExpression(PENALTY);
        assertThat(engine.evaluate(PENALTY, text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"违约金30%", "违约金百分之三十", "违约金百分之二十九点九九", "付款比例70%"})
    void respectsStrictThreshold(String text) {
        assertThat(engine.evaluate(PENALTY, text)).isFalse();
    }

    private ClauseRule rule(String type, String expression) {
        ClauseRule rule = new ClauseRule();
        rule.setClauseType(type);
        rule.setMatchMode(Consts.MATCH_RULE);
        rule.setTriggerExpr(expression);
        return rule;
    }

    @Test
    void groupsAbsentAndMissingSeparately() {
        var clauses = splitter.split("第一条 价款\n付款方式：银行转账。\n第二条 价款\n按月付款。");
        var rules = List.of(rule(Consts.CLAUSE_PRICE, "absent(转账)"),
                rule(Consts.CLAUSE_PRICE, "regex(按月) && absent(发票)"),
                rule(Consts.CLAUSE_DISPUTE, "missing()"), rule(Consts.CLAUSE_ANY, "regex(银行)"));
        assertThat(engine.matchClauseRules(rules, clauses.get(0))).hasSize(1);
        assertThat(engine.matchGroupAbsentRules(rules, clauses)).hasSize(1);
        assertThat(engine.matchMissingRules(rules, clauses)).hasSize(1);
        assertThat(engine.evaluate("num(lte,20,期限{{NUM}}天)", "期限20天")).isTrue();
        assertThatIllegalArgumentException().isThrownBy(() -> engine.validateExpression("pct(bad,30)"));
        assertThatIllegalArgumentException().isThrownBy(() -> engine.validateExpression("bad()"));
    }

    @Test
    void extractsAllSixElementsAndMasksSensitiveValues() {
        var units = splitter.split("甲方：测试公司\n第一条 标的：办公设备。\n第二条 价款\n合同金额为80万元。付款方式：转账。"
                + "\n第三条 违约责任\n违约金按照约定支付。\n第四条 争议解决\n双方应协商解决争议。");
        assertThat(new ElementExtractor().extract(units)).extracting(ElementExtractor.ElementResult::elementType)
                .contains("SUBJECT", "OBJECT", "AMOUNT", "PAYMENT_METHOD", "LIABILITY", "DISPUTE");
        var service = new MaskingService();
        String text = "测试公司，联系人张某，账号1234567890123456";
        var masked = service.mask(text, List.of("测试公司", "张某"));
        assertThat(masked.text()).doesNotContain("测试公司", "张某", "123456");
        assertThat(service.unmask(masked.text(), masked.mapping())).isEqualTo(text);
    }

    @Test
    void modelCanOnlySelectExistingRuleIds() {
        String response = "{\"elements\":[{\"type\":\"AMOUNT\",\"value\":\"80万\"}],\"matchedRuleIds\":[8,8]}";
        assertThat(validator.validateAndParse(response, Set.of(8L)).matchedRuleIds()).containsExactly(8L);
        for (String invalid : List.of("bad", "[]", "{}", "{\"elements\":[]}", response,
                response.replace("8,8", "1.5"), response.replace("AMOUNT", "UNKNOWN"),
                response.replace("80万", ""), response.replace("8,8", "18446744073709551617"))) {
            assertThatThrownBy(() -> validator.validateAndParse(invalid, Set.of(1L)))
                    .isInstanceOf(ModelOutputValidator.SchemaViolationException.class);
        }
    }
}
