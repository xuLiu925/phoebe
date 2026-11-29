package com.rebuild.phoebe.web.controller;

import com.rebuild.phoebe.common.Result;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.config.CptSalesProperties;
import com.rebuild.phoebe.domain.entity.CptAskOrder;
import com.rebuild.phoebe.domain.entity.CptOrder;
import com.rebuild.phoebe.domain.entity.CptSalesOrder;
import com.rebuild.phoebe.domain.service.cpt.CptSalesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** CPT 售卖流程：询价单 → 订单 → 补量 / 下线退款。 */
@Tag(name = "CPT 售卖（询价单与订单）")
@RestController
@RequestMapping("/api/cpt/sales")
@RequiredArgsConstructor
public class CptSalesController {
    private final CptSalesService cptSalesService;

    @Operation(summary = "售卖套餐（周期天数、每份问题数、每份价格）")
    @GetMapping("/packages")
    public Result<List<CptSalesProperties.Package>> packages() {
        return Result.ok(cptSalesService.packages());
    }

    private final com.rebuild.phoebe.domain.service.cpt.CptPromotionService cptPromotionService;

    @Operation(summary = "套餐当前有效的限时优惠（按优先级排序；隐藏的优惠只对管理员可见）")
    @GetMapping("/promotions")
    public Result<List<com.rebuild.phoebe.domain.entity.CptPromotion>> promotions(@org.springframework.web.bind.annotation.RequestParam String packageCode) {
        UserContext.CurrentUser u = UserContext.get();
        return Result.ok(cptPromotionService.validPromotions(packageCode, u != null && u.role() == UserContext.Role.ADMIN));
    }

    @Operation(summary = "询价单列表：广告主看自己的；管理员未代登录时看全部")
    @GetMapping("/ask-orders")
    public Result<List<CptAskOrder>> askOrders() {
        return Result.ok(cptSalesService.listAskOrders(scopeAccountId()));
    }

    @Operation(summary = "销售录入询价单（管理员）")
    @PostMapping("/ask-orders")
    public Result<CptAskOrder> createAskOrder(@RequestBody CptSalesService.AskOrderRequest req) {
        return Result.ok(cptSalesService.createAskOrder(req));
    }

    @Operation(summary = "作废待确认的询价单（管理员）")
    @PostMapping("/ask-orders/{id}/cancel")
    public Result<CptAskOrder> cancelAskOrder(@PathVariable Long id) {
        return Result.ok(cptSalesService.cancelAskOrder(id));
    }

    @Operation(summary = "广告主确认询价单：从余额扣款并生成订单")
    @PostMapping("/ask-orders/{id}/confirm")
    public Result<CptSalesOrder> confirm(@PathVariable Long id) {
        return Result.ok(cptSalesService.confirmAskOrder(id));
    }

    @Operation(summary = "订单列表（含绑定计划、已建问题数）")
    @GetMapping("/orders")
    public Result<List<CptSalesOrder>> orders() {
        return Result.ok(cptSalesService.listOrders(scopeAccountId()));
    }

    @Operation(summary = "订单下线：等待上线全额退款，已上线按未投放天数比例退款，释放问题锁定的时段")
    @PostMapping("/orders/{id}/offline")
    public Result<CptSalesOrder> offline(@PathVariable Long id) {
        return Result.ok(cptSalesService.offlineOrder(id, true));
    }

    @Operation(summary = "订单下的问题排期（含补量）")
    @GetMapping("/orders/{id}/schedules")
    public Result<List<CptOrder>> schedules(@PathVariable Long id) {
        return Result.ok(cptSalesService.schedules(id));
    }

    @Operation(summary = "为订单下的问题补量（管理员）")
    @PostMapping("/orders/{id}/supplements")
    public Result<List<CptOrder>> supplement(@PathVariable Long id, @RequestBody CptSalesService.SupplementRequest req) {
        return Result.ok(cptSalesService.addSupplement(id, req));
    }

    private static Long scopeAccountId() {
        UserContext.CurrentUser u = UserContext.get();
        if (u != null && u.role() == UserContext.Role.ADMIN && u.accountId() == null) {
            return null;
        }
        return UserContext.requireAccountId();
    }
}
