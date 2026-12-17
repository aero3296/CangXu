package com.cangxu.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cangxu.inventory.domain.CxStockReservation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

@Mapper
public interface CxStockReservationMapper extends BaseMapper<CxStockReservation> {

    @Select("SELECT * FROM cx_stock_reservation WHERE sales_item_id = #{salesItemId} FOR UPDATE")
    CxStockReservation selectBySalesItemForUpdate(@Param("salesItemId") Long salesItemId);

    @Update("UPDATE cx_stock_reservation SET status = #{targetStatus}, update_time = NOW() WHERE id = #{id} AND status = 'ACTIVE'")
    int updateStatusIfActive(@Param("id") Long id, @Param("targetStatus") String targetStatus);

    @Select("""
        <script>
        SELECT r.*
        FROM cx_stock_reservation r
        LEFT JOIN cx_inventory i ON i.id = r.inventory_id
        WHERE r.status = 'ACTIVE'
          AND i.id IS NULL
          <if test="warehouseId != null">
            AND r.warehouse_id = #{warehouseId}
          </if>
          <if test="warehouseId == null and allowedWhIds != null">
            AND r.warehouse_id IN
            <foreach collection="allowedWhIds" item="whId" open="(" separator="," close=")">
              #{whId}
            </foreach>
          </if>
        </script>
        """)
    List<CxStockReservation> selectOrphanActiveReservations(@Param("warehouseId") Long warehouseId,
                                                            @Param("allowedWhIds") Collection<Long> allowedWhIds);
}
