package com.cangxu.master.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cangxu.master.domain.CxSku;
import com.cangxu.master.domain.vo.SkuVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

@Mapper
public interface CxSkuMapper extends BaseMapper<CxSku> {

    @Select("""
        <script>
        SELECT s.id,
               s.product_id AS productId,
               p.code AS productCode,
               p.name AS productName,
               s.sku_code AS skuCode,
               s.sku_name AS skuName,
               s.spec_text AS specText,
               s.purchase_price AS purchasePrice,
               s.sale_price AS salePrice,
               s.safety_stock AS safetyStock,
               s.status
        FROM cx_sku s
        INNER JOIN cx_product p ON p.id = s.product_id
        <where>
            <if test="status != null and status != ''">
                AND s.status = #{status}
            </if>
            <if test="keyword != null and keyword != ''">
                AND (
                    s.sku_code LIKE CONCAT('%', #{keyword}, '%')
                    OR s.sku_name LIKE CONCAT('%', #{keyword}, '%')
                    OR p.code LIKE CONCAT('%', #{keyword}, '%')
                    OR p.name LIKE CONCAT('%', #{keyword}, '%')
                )
            </if>
        </where>
        ORDER BY s.id ASC
        </script>
        """)
    Page<SkuVo> selectSkuPage(Page<SkuVo> page, @Param("keyword") String keyword, @Param("status") String status);

    @Select("""
        <script>
        SELECT s.id,
               s.product_id AS productId,
               p.code AS productCode,
               p.name AS productName,
               s.sku_code AS skuCode,
               s.sku_name AS skuName,
               s.spec_text AS specText,
               s.purchase_price AS purchasePrice,
               s.sale_price AS salePrice,
               s.safety_stock AS safetyStock,
               s.status
        FROM cx_sku s
        INNER JOIN cx_product p ON p.id = s.product_id
        WHERE s.id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">
            #{id}
        </foreach>
        ORDER BY s.id ASC
        </script>
        """)
    List<SkuVo> selectSkusByIds(@Param("ids") Collection<Long> ids);
}
