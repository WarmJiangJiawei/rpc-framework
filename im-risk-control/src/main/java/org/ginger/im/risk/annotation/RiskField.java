package org.ginger.im.risk.annotation;

import java.lang.annotation.*;

/**
 * 标识该字段需要被风控引擎抓取并过滤校验
 *
 * @author ginger
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RiskField {
    // 敏感归类：TEXT (常规文本), IMAGE_URL (图片外链)
    String type() default "TEXT";
}
