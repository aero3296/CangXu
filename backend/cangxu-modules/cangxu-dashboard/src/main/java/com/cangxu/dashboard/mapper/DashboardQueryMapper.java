package com.cangxu.dashboard.mapper;

import com.cangxu.dashboard.domain.vo.DashboardOverviewVo;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface DashboardQueryMapper {

    @Data
    class DailyAmountRow {
        private LocalDate bizDate;
        private BigDecimal amount;
    }

    @Data
    class InventorySumRow {
        private Long totalOnHandQty;
        private Long totalReservedQty;
    }

    @Data
    class StatusCountRow {
        private String status;
        private Long cnt;
    }

    @Select("""
        <script>
        SELECT DATE(deliver_time) AS bizDate, COALESCE(SUM(total_amount), 0) AS amount
        FROM cx_sales_delivery
        WHERE deliver_time &gt;= #{startDt} AND deliver_time &lt;= #{endDt}
        <if test="warehouseId != null">
            AND warehouse_id = #{warehouseId}
        </if>
        <if test="warehouseId == null and allowedWhIds != null">
            AND warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                #{whId}
            </foreach>
        </if>
        GROUP BY DATE(deliver_time)
        </script>
        """)
    List<DailyAmountRow> sumSalesDaily(@Param("warehouseId") Long warehouseId,
                                       @Param("allowedWhIds") Collection<Long> allowedWhIds,
                                       @Param("startDt") LocalDateTime startDt,
                                       @Param("endDt") LocalDateTime endDt);

    @Select("""
        <script>
        SELECT DATE(receive_time) AS bizDate, COALESCE(SUM(total_amount), 0) AS amount
        FROM cx_purchase_receipt
        WHERE receive_time &gt;= #{startDt} AND receive_time &lt;= #{endDt}
        <if test="warehouseId != null">
            AND warehouse_id = #{warehouseId}
        </if>
        <if test="warehouseId == null and allowedWhIds != null">
            AND warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                #{whId}
            </foreach>
        </if>
        GROUP BY DATE(receive_time)
        </script>
        """)
    List<DailyAmountRow> sumPurchaseDaily(@Param("warehouseId") Long warehouseId,
                                          @Param("allowedWhIds") Collection<Long> allowedWhIds,
                                          @Param("startDt") LocalDateTime startDt,
                                          @Param("endDt") LocalDateTime endDt);

    @Select("""
        <script>
        SELECT COALESCE(SUM(on_hand_qty), 0) AS totalOnHandQty,
               COALESCE(SUM(reserved_qty), 0) AS totalReservedQty
        FROM cx_inventory
        <where>
            <if test="warehouseId != null">
                AND warehouse_id = #{warehouseId}
            </if>
            <if test="warehouseId == null and allowedWhIds != null">
                AND warehouse_id IN
                <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                    #{whId}
                </foreach>
            </if>
        </where>
        </script>
        """)
    InventorySumRow sumInventoryTotals(@Param("warehouseId") Long warehouseId,
                                       @Param("allowedWhIds") Collection<Long> allowedWhIds);

    @Select("""
        <script>
        SELECT COUNT(*)
        FROM cx_inventory i
        INNER JOIN cx_sku s ON s.id = i.sku_id
        WHERE s.safety_stock &gt; 0
          AND (i.on_hand_qty - i.reserved_qty) &lt; s.safety_stock
        <if test="warehouseId != null">
            AND i.warehouse_id = #{warehouseId}
        </if>
        <if test="warehouseId == null and allowedWhIds != null">
            AND i.warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                #{whId}
            </foreach>
        </if>
        </script>
        """)
    long countLowStock(@Param("warehouseId") Long warehouseId,
                       @Param("allowedWhIds") Collection<Long> allowedWhIds);

    @Select("""
        <script>
        SELECT i.warehouse_id AS warehouseId,
               w.name AS warehouseName,
               s.id AS skuId,
               s.sku_code AS skuCode,
               s.sku_name AS skuName,
               i.on_hand_qty AS onHandQty,
               i.reserved_qty AS reservedQty,
               (i.on_hand_qty - i.reserved_qty) AS availableQty,
               s.safety_stock AS safetyStock,
               (s.safety_stock - (i.on_hand_qty - i.reserved_qty)) AS gapQty
        FROM cx_inventory i
        INNER JOIN cx_sku s ON s.id = i.sku_id
        INNER JOIN cx_warehouse w ON w.id = i.warehouse_id
        WHERE s.safety_stock &gt; 0
          AND (i.on_hand_qty - i.reserved_qty) &lt; s.safety_stock
        <if test="warehouseId != null">
            AND i.warehouse_id = #{warehouseId}
        </if>
        <if test="warehouseId == null and allowedWhIds != null">
            AND i.warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                #{whId}
            </foreach>
        </if>
        ORDER BY gapQty DESC, i.id ASC
        LIMIT 20
        </script>
        """)
    List<DashboardOverviewVo.LowStockItemVo> selectTopLowStocks(@Param("warehouseId") Long warehouseId,
                                                                @Param("allowedWhIds") Collection<Long> allowedWhIds);

    @Select("""
        <script>
        SELECT status, COUNT(*) AS cnt
        FROM cx_purchase_order
        WHERE status IN ('PENDING_APPROVAL', 'PENDING_RECEIPT')
        <if test="warehouseId != null">
            AND warehouse_id = #{warehouseId}
        </if>
        <if test="warehouseId == null and allowedWhIds != null">
            AND warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                #{whId}
            </foreach>
        </if>
        GROUP BY status
        </script>
        """)
    List<StatusCountRow> countPurchaseTodos(@Param("warehouseId") Long warehouseId,
                                            @Param("allowedWhIds") Collection<Long> allowedWhIds);

    @Select("""
        <script>
        SELECT status, COUNT(*) AS cnt
        FROM cx_sales_order
        WHERE status IN ('PENDING_APPROVAL', 'PENDING_DELIVERY')
        <if test="warehouseId != null">
            AND warehouse_id = #{warehouseId}
        </if>
        <if test="warehouseId == null and allowedWhIds != null">
            AND warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                #{whId}
            </foreach>
        </if>
        GROUP BY status
        </script>
        """)
    List<StatusCountRow> countSalesTodos(@Param("warehouseId") Long warehouseId,
                                         @Param("allowedWhIds") Collection<Long> allowedWhIds);

    @Select("""
        <script>
        SELECT 'PURCHASE' AS orderType,
               o.id AS orderId,
               o.order_no AS orderNo,
               o.warehouse_id AS warehouseId,
               w.name AS warehouseName,
               o.supplier_name AS partyName,
               o.status,
               o.total_qty AS totalQty,
               o.create_time AS createTime
        FROM cx_purchase_order o
        INNER JOIN cx_warehouse w ON w.id = o.warehouse_id
        WHERE o.status IN ('PENDING_APPROVAL', 'PENDING_RECEIPT')
        <if test="warehouseId != null">
            AND o.warehouse_id = #{warehouseId}
        </if>
        <if test="warehouseId == null and allowedWhIds != null">
            AND o.warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                #{whId}
            </foreach>
        </if>
        ORDER BY o.create_time DESC, o.id DESC
        LIMIT 20
        </script>
        """)
    List<DashboardOverviewVo.TodoItemVo> selectTopPurchaseTodos(@Param("warehouseId") Long warehouseId,
                                                                @Param("allowedWhIds") Collection<Long> allowedWhIds);

    @Select("""
        <script>
        SELECT 'SALES' AS orderType,
               o.id AS orderId,
               o.order_no AS orderNo,
               o.warehouse_id AS warehouseId,
               w.name AS warehouseName,
               o.customer_name AS partyName,
               o.status,
               o.total_qty AS totalQty,
               o.create_time AS createTime
        FROM cx_sales_order o
        INNER JOIN cx_warehouse w ON w.id = o.warehouse_id
        WHERE o.status IN ('PENDING_APPROVAL', 'PENDING_DELIVERY')
        <if test="warehouseId != null">
            AND o.warehouse_id = #{warehouseId}
        </if>
        <if test="warehouseId == null and allowedWhIds != null">
            AND o.warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                #{whId}
            </foreach>
        </if>
        ORDER BY o.create_time DESC, o.id DESC
        LIMIT 20
        </script>
        """)
    List<DashboardOverviewVo.TodoItemVo> selectTopSalesTodos(@Param("warehouseId") Long warehouseId,
                                                             @Param("allowedWhIds") Collection<Long> allowedWhIds);
}
