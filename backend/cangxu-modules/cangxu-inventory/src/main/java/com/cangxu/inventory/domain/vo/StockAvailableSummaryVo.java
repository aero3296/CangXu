package com.cangxu.inventory.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 销售开单/审核时的仓库可用库存预览摘要（仅作前端提示，扣减仍以服务端事务为准）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StockAvailableSummaryVo {
    private Long skuId;
    private int onHandQty;
    private int reservedQty;
    private int availableQty;
}
