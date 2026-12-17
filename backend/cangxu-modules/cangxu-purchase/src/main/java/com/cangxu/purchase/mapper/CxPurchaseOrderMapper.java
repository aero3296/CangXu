package com.cangxu.purchase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cangxu.purchase.domain.CxPurchaseOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CxPurchaseOrderMapper extends BaseMapper<CxPurchaseOrder> {

    @Select("SELECT * FROM cx_purchase_order WHERE id = #{id} FOR UPDATE")
    CxPurchaseOrder selectByIdForUpdate(@Param("id") Long id);
}
