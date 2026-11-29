package com.rebuild.phoebe.domain.service.cpt;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.domain.entity.CptPromotion;
import com.rebuild.phoebe.domain.repository.CptPromotionRepository;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * CPT 限时优惠：维护、查询有效优惠、计算优惠后每份价格。
 * <ul>
 *   <li>[C] 有效 = 开关打开、生效时间 &lt; 失效时间、当前时间在有效期内</li>
 *   <li>[C] 隐藏的优惠不对外披露：广告主看不到，只能由销售在询价单上指定 [I]</li>
 *   <li>[I] 销售未指定时，自动使用该套餐优先级最高的未隐藏有效优惠</li>
 * </ul>
 */
@Slf4j
@Service
public class CptPromotionService {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private CptPromotionRepository repository;

    @Data
    public static class PromotionRequest {
        private String packageCode;
        private String title;
        private String discount;
        private LocalDateTime effectTime;
        private LocalDateTime expireTime;
        private Boolean hidden;
        private Integer promoOrder;
    }

    public List<CptPromotion> listAll() {
        return repository.findAllByOrderByIdDesc();
    }

    /** 某套餐当前有效的优惠，按优先级从高到低；includeHidden=false 时不含隐藏优惠。 */
    public List<CptPromotion> validPromotions(String packageCode, boolean includeHidden) {
        LocalDateTime now = LocalDateTime.now();
        return repository.findByPackageCode(packageCode).stream()
                .filter(p -> p.isValid(now))
                .filter(p -> includeHidden || !Boolean.TRUE.equals(p.getHidden()))
                .sorted(Comparator.comparing((CptPromotion p) -> p.getPromoOrder() == null ? 0 : p.getPromoOrder()).reversed()
                        .thenComparing(CptPromotion::getId))
                .toList();
    }

    /**
     * 询价单使用的优惠：指定了 id 则校验有效且套餐一致；否则自动取优先级最高的未隐藏有效优惠。
     */
    public Optional<CptPromotion> resolve(String packageCode, Long promotionId) {
        if (promotionId == null) {
            return validPromotions(packageCode, false).stream().findFirst();
        }
        CptPromotion p = repository.findById(promotionId).orElseThrow(() -> BizException.notFound("优惠"));
        if (!packageCode.equals(p.getPackageCode())) {
            throw BizException.badRequest("优惠不适用于该套餐");
        }
        if (!p.isValid(LocalDateTime.now())) {
            throw BizException.state("优惠未生效或已过期");
        }
        return Optional.of(p);
    }

    /** 优惠后的每份价格（不低于 0，保留两位小数）。 */
    public static BigDecimal apply(BigDecimal unitPrice, CptPromotion p) {
        if (p == null) {
            return unitPrice;
        }
        JsonNode d = parse(p.getDiscount());
        BigDecimal value = new BigDecimal(d.get("value").asText());
        BigDecimal price = switch (d.get("type").asText()) {
            case "RATE" -> unitPrice.multiply(value);
            case "MINUS" -> unitPrice.subtract(value);
            default -> throw BizException.badRequest("不支持的优惠类型");
        };
        return price.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional
    public CptPromotion create(PromotionRequest req) {
        if (req.getPackageCode() == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw BizException.badRequest("请填写套餐和优惠提示信息");
        }
        if (req.getEffectTime() == null || req.getExpireTime() == null || !req.getEffectTime().isBefore(req.getExpireTime())) {
            throw BizException.badRequest("生效时间需早于失效时间");
        }
        JsonNode d = parse(req.getDiscount());
        String type = d.path("type").asText();
        BigDecimal value = new BigDecimal(d.path("value").asText("0"));
        if ("RATE".equals(type) && (value.signum() <= 0 || value.compareTo(BigDecimal.ONE) >= 0)) {
            throw BizException.badRequest("折扣需在 0~1 之间（例如 0.9 表示九折）");
        }
        if ("MINUS".equals(type) && value.signum() <= 0) {
            throw BizException.badRequest("立减金额需大于 0");
        }
        if (!"RATE".equals(type) && !"MINUS".equals(type)) {
            throw BizException.badRequest("优惠类型只支持 RATE（打折）和 MINUS（每份立减）");
        }
        CptPromotion p = new CptPromotion();
        p.setPackageCode(req.getPackageCode());
        p.setTitle(req.getTitle().trim());
        p.setDiscount(req.getDiscount());
        p.setEffectTime(req.getEffectTime());
        p.setExpireTime(req.getExpireTime());
        p.setStatus(true);
        p.setHidden(Boolean.TRUE.equals(req.getHidden()));
        p.setPromoOrder(req.getPromoOrder() == null ? 0 : req.getPromoOrder());
        return repository.save(p);
    }

    @Transactional
    public CptPromotion setStatus(Long id, boolean status) {
        CptPromotion p = repository.findById(id).orElseThrow(() -> BizException.notFound("优惠"));
        p.setStatus(status);
        return repository.save(p);
    }

    private static JsonNode parse(String json) {
        try {
            JsonNode d = MAPPER.readTree(json == null ? "" : json);
            if (d == null || !d.has("type") || !d.has("value")) {
                throw BizException.badRequest("优惠配置需为 {\"type\":\"RATE|MINUS\",\"value\":数值}");
            }
            return d;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw BizException.badRequest("优惠配置不是合法的 JSON");
        }
    }
}
