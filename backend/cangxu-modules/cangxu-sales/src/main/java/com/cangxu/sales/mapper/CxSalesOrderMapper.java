package com.cangxu.sales.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cangxu.sales.domain.CxSalesOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CxSalesOrderMapper extends BaseMapper<CxSalesOrder> {

    @Select("SELECT * FROM cx_sales_order WHERE id = #{id} FOR UPDATE")
    CxSalesOrder selectByIdForUpdate(@Param("id") Long id);
}
