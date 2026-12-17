package com.cangxu.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.vo.InventoryStockVo;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;

@Mapper
public interface CxInventoryMapper extends BaseMapper<CxInventory> {

    @Insert("INSERT IGNORE INTO cx_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, balance_version, update_time) " +
        "VALUES (#{id}, #{warehouseId}, #{skuId}, 0, 0, 0, NOW())")
    int insertIgnoreZero(@Param("id") Long id,
                         @Param("warehouseId") Long warehouseId,
                         @Param("skuId") Long skuId);

    @Select("SELECT * FROM cx_inventory WHERE warehouse_id = #{warehouseId} AND sku_id = #{skuId} FOR UPDATE")
    CxInventory selectForUpdate(@Param("warehouseId") Long warehouseId,
                                @Param("skuId") Long skuId);

    @Update("UPDATE cx_inventory SET on_hand_qty = on_hand_qty + #{qty}, balance_version = balance_version + 1, update_time = NOW() " +
        "WHERE id = #{id} AND balance_version = #{expectedVersion}")
    int increaseOnHand(@Param("id") Long id,
                       @Param("qty") int qty,
                       @Param("expectedVersion") long expectedVersion);

    @Update("UPDATE cx_inventory SET reserved_qty = reserved_qty + #{qty}, balance_version = balance_version + 1, update_time = NOW() " +
        "WHERE id = #{id} AND balance_version = #{expectedVersion} AND (on_hand_qty - reserved_qty) >= #{qty}")
    int reserveStock(@Param("id") Long id,
                     @Param("qty") int qty,
                     @Param("expectedVersion") long expectedVersion);

    @Update("UPDATE cx_inventory SET reserved_qty = reserved_qty - #{qty}, balance_version = balance_version + 1, update_time = NOW() " +
        "WHERE id = #{id} AND balance_version = #{expectedVersion} AND reserved_qty >= #{qty}")
    int releaseReservedStock(@Param("id") Long id,
                             @Param("qty") int qty,
                             @Param("expectedVersion") long expectedVersion);

    @Update("UPDATE cx_inventory SET on_hand_qty = on_hand_qty - #{qty}, reserved_qty = reserved_qty - #{qty}, balance_version = balance_version + 1, update_time = NOW() " +
        "WHERE id = #{id} AND balance_version = #{expectedVersion} AND on_hand_qty >= #{qty} AND reserved_qty >= #{qty}")
    int deductReservedAndOnHand(@Param("id") Long id,
                                @Param("qty") int qty,
                                @Param("expectedVersion") long expectedVersion);

    @Select("""
        <script>
        SELECT i.id,
               i.warehouse_id AS warehouseId,
               w.code AS warehouseCode,
               w.name AS warehouseName,
               i.sku_id AS skuId,
               s.product_id AS productId,
               p.name AS productName,
               s.sku_code AS skuCode,
               s.sku_name AS skuName,
               s.spec_text AS specText,
               i.on_hand_qty AS onHandQty,
               i.reserved_qty AS reservedQty,
               (i.on_hand_qty - i.reserved_qty) AS availableQty,
               COALESCE(s.safety_stock, 0) AS safetyStock,
               CASE WHEN COALESCE(s.safety_stock, 0) &gt; 0 AND (i.on_hand_qty - i.reserved_qty) &lt; s.safety_stock THEN 1 ELSE 0 END AS lowStock,
               i.balance_version AS balanceVersion,
               i.update_time AS updateTime
        FROM cx_inventory i
        INNER JOIN cx_warehouse w ON w.id = i.warehouse_id
        INNER JOIN cx_sku s ON s.id = i.sku_id
        INNER JOIN cx_product p ON p.id = s.product_id
        <where>
            <if test="warehouseId != null">
                AND i.warehouse_id = #{warehouseId}
            </if>
            <if test="warehouseId == null and allowedWhIds != null">
                AND i.warehouse_id IN
                <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
                    #{whId}
                </foreach>
            </if>
            <if test="keyword != null and keyword != ''">
                AND (s.sku_code LIKE CONCAT('%', #{keyword}, '%') OR s.sku_name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="lowStockOnly == true">
                AND COALESCE(s.safety_stock, 0) &gt; 0 AND (i.on_hand_qty - i.reserved_qty) &lt; s.safety_stock
            </if>
        </where>
        ORDER BY i.update_time DESC, i.id ASC
        </script>
        """)
    Page<InventoryStockVo> selectStockPage(Page<InventoryStockVo> page,
                                           @Param("warehouseId") Long warehouseId,
                                           @Param("allowedWhIds") Collection<Long> allowedWhIds,
                                           @Param("keyword") String keyword,
                                           @Param("lowStockOnly") Boolean lowStockOnly);
}
