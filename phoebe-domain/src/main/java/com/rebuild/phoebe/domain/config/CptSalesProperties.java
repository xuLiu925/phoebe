package com.rebuild.phoebe.domain.config;

import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * CPT 售卖套餐（application.yml 前缀 phoebe.cpt.sales）。
 * 对应原项目子资源（subResource）的周期列表：每个周期有天数、每份可建问题数（ideaLimitSize）。
 * 套餐名称与价格为示例 [U]。
 */
@Data
@ConfigurationProperties(prefix = "phoebe.cpt.sales")
@Evidence(level = EvidenceLevel.UNKNOWN, note = "周期天数与每份问题数的结构已确认；具体套餐与价格为示例")
public class CptSalesProperties {
    private List<Package> packages = new ArrayList<>(List.of(
            pkg("ZSYX_CPT_STANDARD", "知识营销 CPT 标准包", period(7, 3, "2000"), period(30, 10, "7000")),
            pkg("ZSYX_CPT_LITE", "知识营销 CPT 轻量包", period(7, 1, "800"), period(15, 2, "1500"))));
    /** 单次补量最长天数 [U]。 */
    private int maxSupplementDays = 30;

    @Data
    public static class Package {
        private String code;
        private String name;
        private List<Period> periods = new ArrayList<>();
    }

    @Data
    public static class Period {
        private int days;
        /** 每份可建问题数。 */
        private int ideaLimitSize;
        /** 每份价格。 */
        private BigDecimal price;
    }

    private static Package pkg(String code, String name, Period... periods) {
        Package p = new Package();
        p.setCode(code);
        p.setName(name);
        p.setPeriods(new ArrayList<>(List.of(periods)));
        return p;
    }

    private static Period period(int days, int ideaLimitSize, String price) {
        Period p = new Period();
        p.setDays(days);
        p.setIdeaLimitSize(ideaLimitSize);
        p.setPrice(new BigDecimal(price));
        return p;
    }
}
