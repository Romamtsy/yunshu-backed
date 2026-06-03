package com.cool.modules.x2.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 小红书代理商数据集
 */
@Getter
@Setter
@Table(value = "xhs_SPU_detail", comment = "小红书 SPU 投放详情")
public class SPUDetailEntity extends BaseEntity<SPUDetailEntity> {

    @ColumnDefine(comment = "日期")
    @Schema(title = "日期", description = "格式：`yyyy-mm-dd`")
    private LocalDate dateKey;

    @ColumnDefine(comment = "SPU 名称")
    private String spuName;

    @ColumnDefine(comment = "SPU ID")
    private String spuId;

    @ColumnDefine(comment = "SPU一级类目名称")
    private String commercialTaxonomyName1;

    @ColumnDefine(comment = "SPU二级类目名称")
    private String commercialTaxonomyName2;

    @ColumnDefine(comment = "品牌名称")
    private String brandName;

    @ColumnDefine(comment = "子账号ID")
    private String virtualSellerId;

    @ColumnDefine(comment = "子账号名称")
    private String virtualSellerName;

    @ColumnDefine(comment = "关联客户名称")
    private String brandCompanyName;

    @ColumnDefine(comment = "服务模式")
    private String agentMode;

    @ColumnDefine(comment = "是否独占（1是 0否）")
    private String isExclusive;

    @ColumnDefine(comment = "是否always on投放")
    private String isAlwaysOnSpu;

    @ColumnDefine(comment = "竞价现金消耗")
    private BigDecimal rtbCashCost;

    @ColumnDefine(comment = "种草现金消耗")
    private BigDecimal seedingCashCost;

    @ColumnDefine(comment = "闭环电商现金消耗")
    private BigDecimal closedArkCashCost;

    @ColumnDefine(comment = "线索现金消耗")
    private BigDecimal clueCashCost;

    @ColumnDefine(comment = "曝光量（Imp Count）")
    private Long impCnt;

    @ColumnDefine(comment = "点击量（Click Count）")
    private Long clickCnt;

    @ColumnDefine(comment = "点击率 CTR")
    private String ctr;

    @ColumnDefine(comment = "SPU笔记阅读量")
    private String noteReadNumInfo;

    @ColumnDefine(comment = "SPU搜索量")
    private String searchNumInfo;

    @ColumnDefine(comment = "SPU NPS")
    private String npsInfo;

    @ColumnDefine(comment = "SPU近30天AIPS数量")
    private String aipsCrowdLevelInfo;

    // -----------------------------统计数据------------------------------------

    @ColumnDefine(comment = "所属双月")
    private String twoMonth;

    @ColumnDefine(comment = "单spu蒲公英总消耗", type = "DECIMAL(15,2)")
    private BigDecimal spuPgyCostAll;

    @ColumnDefine(comment = "单spu双月总消耗", type = "DECIMAL(15,2)")
    private BigDecimal rtbCashCostAll;

    @ColumnDefine(comment = "单spu双月种草总消耗", type = "DECIMAL(15,2)")
    private BigDecimal seedingCashCostAll;

    @ColumnDefine(comment = "单spu双月闭环电商总消耗", type = "DECIMAL(15,2)")
    private BigDecimal closedArkCashCostAll;

    @ColumnDefine(comment = "单spu双月线索现金总消耗", type = "DECIMAL(15,2)")
    private BigDecimal clueCashCostAll;

    @ColumnDefine(comment = "是否满足双投spu")
    private int isDoubleMeetSpu;

    @ColumnDefine(comment = "是否满足种销双投")
    private int isPlantingSell;

    @ColumnDefine(comment = "行业类别")
    private String industry;

}
