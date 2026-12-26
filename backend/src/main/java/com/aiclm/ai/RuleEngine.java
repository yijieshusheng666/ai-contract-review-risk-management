package com.aiclm.ai;

import com.aiclm.common.Consts;
import com.aiclm.entity.ClauseRule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 规则比对层：执行确定性规则，不依赖模型。
 * 触发条件表达式语法（条件以 " && " 连接）：
 *   regex(正则)                条款文本命中正则
 *   absent(正则)               该类型条款整体未出现指定内容（按条款类型分组比对）
 *   pct(op,阈值[,锚点正则])     抽取百分比数值与阈值比较，锚点中的 {{NUM}} 代表数值占位
 *   num(op,阈值,锚点正则)       抽取数值与阈值比较
 *   missing()                  全合同缺失该类型条款（合同级规则）
 *   semantic()                 语义匹配规则，仅由模型判定
 * op 取值：gt、gte、lt、lte
 */
@Component
public class RuleEngine {

    private static final Logger log = LoggerFactory.getLogger(RuleEngine.class);

    private static final String NUM_TOKEN = "{{NUM}}";
    private static final String PERCENT_PATTERN =
            "(?:\\d+(?:\\.\\d+)?\\s*[%％]|百分之[零一二三四五六七八九十百千万点两\\d]+)";
    private static final String NUMBER_PATTERN = "\\d[\\d,]*(?:\\.\\d+)?";
    private static final String SEPARATOR = " && ";

    private static final Pattern CN_PERCENT = Pattern.compile("百分之([零一二三四五六七八九十百千万点两\\d]+)");
    private static final Pattern ARABIC = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)");

    public record MatchedRule(ClauseRule rule, String clauseNo, String clauseText) {
    }

    /** 条款级规则比对 */
    public List<MatchedRule> matchClauseRules(List<ClauseRule> rules, ClauseUnit clause) {
        List<MatchedRule> matched = new ArrayList<>();
        for (ClauseRule rule : rules) {
            if (!Consts.MATCH_RULE.equals(rule.getMatchMode()) || !appliesTo(rule, clause.clauseType())) {
                continue;
            }
            String expr = rule.getTriggerExpr() == null ? "" : rule.getTriggerExpr().trim();
            if (isContractLevel(expr) || isSemantic(expr) || containsAbsent(expr)) {
                continue;
            }
            if (evaluate(expr, clause.text())) {
                matched.add(new MatchedRule(rule, clause.clauseNo(), clause.text()));
            }
        }
        return matched;
    }

    /**
     * 缺失类规则比对：absent() 表示该类型条款整体缺少某项约定，
     * 因此按条款类型分组后比对，避免在同类型的其他条款上误报
     */
    public List<MatchedRule> matchGroupAbsentRules(List<ClauseRule> rules, List<ClauseUnit> clauses) {
        List<MatchedRule> matched = new ArrayList<>();
        for (ClauseRule rule : rules) {
            if (!Consts.MATCH_RULE.equals(rule.getMatchMode())) {
                continue;
            }
            String expr = rule.getTriggerExpr() == null ? "" : rule.getTriggerExpr().trim();
            if (isContractLevel(expr) || isSemantic(expr) || !containsAbsent(expr)) {
                continue;
            }
            List<ClauseUnit> group = Consts.CLAUSE_ANY.equals(rule.getClauseType())
                    ? clauses
                    : clauses.stream().filter(c -> rule.getClauseType().equals(c.clauseType())).toList();
            if (group.isEmpty()) {
                // 该类型条款整体缺失，由 missing() 规则负责
                continue;
            }
            String joined = group.stream().map(ClauseUnit::text).collect(Collectors.joining("\n"));
            if (evaluate(expr, joined)) {
                matched.add(new MatchedRule(rule, group.get(0).clauseNo(), ""));
            }
        }
        return matched;
    }

    /** 合同级缺失条款规则比对 */
    public List<MatchedRule> matchMissingRules(List<ClauseRule> rules, List<ClauseUnit> clauses) {
        Set<String> presentTypes = clauses.stream().map(ClauseUnit::clauseType).collect(Collectors.toSet());
        List<MatchedRule> matched = new ArrayList<>();
        for (ClauseRule rule : rules) {
            if (!Consts.MATCH_RULE.equals(rule.getMatchMode())) {
                continue;
            }
            String expr = rule.getTriggerExpr() == null ? "" : rule.getTriggerExpr().trim();
            if (!isContractLevel(expr) || Consts.CLAUSE_ANY.equals(rule.getClauseType())) {
                continue;
            }
            if (!presentTypes.contains(rule.getClauseType())) {
                matched.add(new MatchedRule(rule, "全文", ""));
            }
        }
        return matched;
    }

    /** 规则保存前的表达式语法校验 */
    public void validateExpression(String expr) {
        if (expr == null || expr.isBlank()) {
            throw new IllegalArgumentException("触发条件不能为空");
        }
        for (String part : expr.split(SEPARATOR)) {
            String trimmed = part.trim();
            int open = trimmed.indexOf('(');
            int close = trimmed.lastIndexOf(')');
            if (open < 0 || close < open) {
                throw new IllegalArgumentException("条件格式错误：" + trimmed);
            }
            String name = trimmed.substring(0, open).trim().toLowerCase();
            String args = trimmed.substring(open + 1, close);
            switch (name) {
                case "regex", "absent" -> compile(args);
                case "pct", "num" -> {
                    String[] parts = splitArgs(args);
                    if (parts.length < 2) {
                        throw new IllegalArgumentException("数值条件缺少阈值：" + trimmed);
                    }
                    if (!Set.of("gt", "gte", "lt", "lte").contains(parts[0])
                            || !Double.isFinite(Double.parseDouble(parts[1]))) {
                        throw new IllegalArgumentException("无效的比较运算符或阈值");
                    }
                    if (parts.length > 2 && !parts[2].isBlank()) {
                        compile(parts[2].replace(NUM_TOKEN, PERCENT_PATTERN));
                    }
                }
                case "missing", "semantic" -> {
                    // 合同级与语义规则无需表达式校验
                }
                default -> throw new IllegalArgumentException("不支持的条件类型：" + name);
            }
        }
    }

    public boolean evaluate(String expr, String text) {
        for (String part : expr.split(SEPARATOR)) {
            if (!evaluateCondition(part.trim(), text)) {
                return false;
            }
        }
        return true;
    }

    private boolean evaluateCondition(String part, String text) {
        int open = part.indexOf('(');
        int close = part.lastIndexOf(')');
        if (open < 0 || close < open) {
            log.warn("规则表达式格式错误：{}", part);
            return false;
        }
        String name = part.substring(0, open).trim().toLowerCase();
        String args = part.substring(open + 1, close);
        try {
            return switch (name) {
                case "regex" -> compile(args).matcher(text).find();
                case "absent" -> !compile(args).matcher(text).find();
                case "pct" -> compareNumeric(args, text, PERCENT_PATTERN);
                case "num" -> compareNumeric(args, text, NUMBER_PATTERN);
                default -> false;
            };
        } catch (Exception e) {
            log.warn("规则表达式执行失败：{}，原因：{}", part, e.getMessage());
            return false;
        }
    }

    private boolean compareNumeric(String args, String text, String defaultPattern) {
        String[] parts = splitArgs(args);
        if (parts.length < 2) {
            return false;
        }
        String op = parts[0].toLowerCase();
        double threshold = Double.parseDouble(parts[1]);
        String anchor = parts.length > 2 && !parts[2].isBlank() ? parts[2] : defaultPattern;
        String regex = anchor.replace(NUM_TOKEN, defaultPattern);
        Matcher matcher = compile(regex).matcher(text);
        Pattern numeric = compile(defaultPattern);
        while (matcher.find()) {
            Matcher numbers = numeric.matcher(matcher.group());
            while (numbers.find()) {
                Double value = parseNumber(numbers.group());
                if (value != null && switch (op) {
                    case "gt" -> value > threshold;
                    case "gte" -> value >= threshold;
                    case "lt" -> value < threshold;
                    case "lte" -> value <= threshold;
                    default -> false;
                }) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 按逗号切分 pct/num 的参数
     *
     * 锚点本身是正则，其中的 {0,30}、{2,} 这类量词也含逗号。
     * 因此不能直接 indexOf(',')，必须跳过量词花括号内部与外层括号内部，
     * 否则锚点会被切成残缺的正则（曾导致"违约金 35%"规则静默失效）。
     */
    private String[] splitArgs(String args) {
        List<String> parts = new ArrayList<>(3);
        int depth = 0;
        int brace = 0;
        int start = 0;
        for (int i = 0; i < args.length(); i++) {
            char c = args.charAt(i);
            if (c == '\\') {
                // 跳过转义字符，避免 \[ 之类被误判
                i++;
                continue;
            }
            if (brace > 0) {
                // 量词内部：只关心闭合花括号
                if (c == '}') {
                    brace--;
                }
                continue;
            }
            if (c == '{') {
                brace++;
                continue;
            }
            if (c == '(') {
                depth++;
                continue;
            }
            if (c == ')') {
                depth = Math.max(0, depth - 1);
                continue;
            }
            if (c == ',' && depth == 0) {
                parts.add(args.substring(start, i).trim());
                start = i + 1;
            }
        }
        parts.add(args.substring(start).trim());
        return parts.toArray(new String[0]);
    }

    private Pattern compile(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    }

    private boolean appliesTo(ClauseRule rule, String clauseType) {
        return Consts.CLAUSE_ANY.equals(rule.getClauseType()) || rule.getClauseType().equals(clauseType);
    }

    private boolean isContractLevel(String expr) {
        return expr.toLowerCase().startsWith("missing(");
    }

    private boolean isSemantic(String expr) {
        return expr.toLowerCase().startsWith("semantic(");
    }

    private boolean containsAbsent(String expr) {
        return expr.toLowerCase().contains("absent(");
    }

    /** 解析数值：支持阿拉伯数字与“百分之三十五”这类中文数字 */
    static Double parseNumber(String value) {
        if (value == null) {
            return null;
        }
        Matcher chinese = CN_PERCENT.matcher(value);
        if (chinese.find()) {
            return chineseToDouble(chinese.group(1));
        }
        Matcher arabic = ARABIC.matcher(value);
        Double last = null;
        while (arabic.find()) {
            last = Double.parseDouble(arabic.group(1).replace(",", ""));
        }
        return last;
    }

    static double chineseToDouble(String value) {
        String[] parts = value.split("点");
        double integerPart = chineseToLong(parts[0]);
        if (parts.length == 1) {
            return integerPart;
        }
        String decimal = parts[1];
        double scale = Math.pow(10, decimal.length());
        long decimalValue = chineseToLong(decimal);
        return integerPart + decimalValue / scale;
    }

    private static long chineseToLong(String value) {
        if (value.matches("[零一二两三四五六七八九0-9]+")) {
            long digits = 0;
            for (char c : value.replace('两', '二').toCharArray()) {
                digits = digits * 10 + (Character.isDigit(c) ? c - '0' : "零一二三四五六七八九".indexOf(c));
            }
            return digits;
        }
        long result = 0;
        long section = 0;
        long number = 0;
        for (char c : value.replace('两', '二').toCharArray()) {
            if (Character.isDigit(c)) {
                number = c - '0';
            } else if ("零一二两三四五六七八九".indexOf(c) >= 0) {
                number = "零一二三四五六七八九".indexOf(c);
            } else {
                long unit = switch (c) {
                    case '十' -> 10;
                    case '百' -> 100;
                    case '千' -> 1000;
                    case '万' -> 10000;
                    default -> 0;
                };
                if (unit == 10000) {
                    section = (section + number) * unit;
                    result += section;
                    section = 0;
                } else if (unit > 0) {
                    section += (number == 0 ? 1 : number) * unit;
                }
                number = 0;
            }
        }
        return result + section + number;
    }
}
