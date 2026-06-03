package com.cool.modules.x2.mapper;

import com.cool.modules.x2.entity.SPUDetailEntity;
import com.mybatisflex.core.BaseMapper;
import com.cool.modules.x2.vo.SPUDoubleMeetSpuPageVo;
import com.mybatisflex.core.paginate.Page;
import io.lettuce.core.dynamic.annotation.Param;
import org.apache.ibatis.annotations.Select;

public interface SPUDetailMapper extends BaseMapper<SPUDetailEntity> {

    /**
     * 分页查询 SPU 双月统计
     */
    @Select("""
    SELECT
    	spu_name AS spuName,
    	spu_id AS spuId,
    	virtual_seller_id AS virtualSellerId,
    	virtual_seller_name AS virtualSellerName,
    	SUM(rtb_cash_cost) as rtbCashCostAll,
    	SUM(seeding_cash_cost) as seedingCashCostAll,
    	SUM(clue_cash_cost) as clueCashCostAll,
    	SUM(closed_ark_cash_cost) as closedArkCashCostAll,
    	spu_pgy_cost_all AS pgyTotalCost,
    	rtb_cash_cost_all AS doubleMonthTotalCost,
    	two_month AS doubleMonth,
    	is_double_meet_spu AS isDoubleInvest,
    	industry AS industryCategory
    FROM
    	xhs_spu_detail
    WHERE two_month = #{doubleMonth} AND industry = '消费品'
    GROUP BY
      spu_name,
    	spu_id,
    	virtual_seller_id,
    	virtual_seller_name,
    	spu_pgy_cost_all,
    	rtb_cash_cost_all,
    	two_month,
    	is_double_meet_spu,
    	industry
    """)
    Page<SPUDoubleMeetSpuPageVo> SPUDoubleMeetSpuPage(
            Page<SPUDoubleMeetSpuPageVo> page,
            @Param("spuName") String spuName,
            @Param("virtualSellerName") String virtualSellerName,
            @Param("doubleMonth") String doubleMonth,
            @Param("industryCategory") String industryCategory
    );

}
