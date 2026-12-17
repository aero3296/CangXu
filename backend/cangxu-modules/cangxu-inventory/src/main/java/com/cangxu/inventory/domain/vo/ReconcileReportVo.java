package com.cangxu.inventory.domain.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ReconcileReportVo {
    private LocalDateTime checkedAt;
    private String warehouseScope;
    private int totalInventoryRows;
    private int matchedRows;
    private int discrepancyRows;
    private boolean balanced;
    private long totalOnHandQty;
    private long totalReservedQty;
    private int queryCount;
    private List<ReconcileDiscrepancyVo> discrepancies;
}
