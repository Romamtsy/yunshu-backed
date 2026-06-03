package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "tiktok_chuanchuan_high_quality_material", comment = "千川优质素材激励指标明细表")
public class ChuanChuanHighQualityMaterialEntity extends BaseEntity<ChuanChuanHighQualityMaterialEntity> {

    @ColumnDefine(comment = "投放账户ID")
    private String advertiserId;

    @ColumnDefine(comment = "客户信息（名称）")
    private String customerName;

    @ColumnDefine(comment = "客户信息（ID）")
    private String customerId;

    @ColumnDefine(comment = "代理信息（名称）")
    private String agentName;

    @ColumnDefine(comment = "代理信息（ID）")
    private String agentId;

    @ColumnDefine(comment = "代理商集团名称")
    private String agentGroupName;

    @ColumnDefine(comment = "素材id")
    private String materialId;

    @ColumnDefine(comment = "代理公司信息（名称）")
    private String agentCompanyName;

    @ColumnDefine(comment = "代理公司信息（ID）")
    private String agentCompanyId;

    @ColumnDefine(comment = "客户集团（名称）")
    private String customerGroupName;

    @ColumnDefine(comment = "客户集团（ID）")
    private String customerGroupId;

    @ColumnDefine(comment = "是否千川优质素材")
    private String isHighQuality;

    @ColumnDefine(type = "DECIMAL(18,2)", comment = "非收优质素材竞价业绩")
    private Double highQualityPerformance;

    @ColumnDefine(comment = "是否优质&星图素材")
    private String isStarHighQuality;

    @ColumnDefine(type = "DECIMAL(18,2)", comment = "非收优质&星图素材竞价业绩")
    private Double starHighQualityPerformance;
}