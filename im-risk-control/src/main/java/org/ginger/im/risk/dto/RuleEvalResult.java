package org.ginger.im.risk.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 工业级风控策略评估标准结构化结果实体 (Enterprise Rule Evaluation Result)
 * 具备命中规则键、处置动作、违规原因、触发敏感词及精准耗时
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RuleEvalResult {

    // 是否通过合规风控校验
    private boolean passed;

    // 命中的风控策略规则 Key
    private String matchedRuleKey;

    // 命中的策略规则名称
    private String matchedRuleName;

    // 触发关断处置动作: REJECT (阻断), WARN (警告), SILENT_DROP (静默丢弃), REVIEW (转人工)
    private String actionType;

    // 风控拦截详细原因或说明
    private String reason;

    // 命中的敏感词或正则表达式匹配项
    private List<String> matchedTokens;

    // 规则评估耗时 (毫秒)
    private double executionTimeMs;

    public static RuleEvalResult pass() {
        return RuleEvalResult.builder()
                .passed(true)
                .actionType("PASS")
                .reason("全站合规校验通过")
                .executionTimeMs(0.0)
                .build();
    }

    public static RuleEvalResult reject(String ruleKey, String ruleName, String actionType, String reason, double timeMs) {
        return RuleEvalResult.builder()
                .passed(false)
                .matchedRuleKey(ruleKey)
                .matchedRuleName(ruleName)
                .actionType(actionType != null ? actionType : "REJECT")
                .reason(reason)
                .executionTimeMs(timeMs)
                .build();
    }
}
