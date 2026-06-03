package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "prediction_spill", comment = "抖音-吐点预测")
public class PredictionSpillEntity extends BaseEntity<PredictionSpillEntity> {

    @ColumnDefine(comment = "业务")
    private String business;

    @ColumnDefine(comment = "竞价类别")
    private String biddingcategory;

    @ColumnDefine(comment = "运营策略")
    private String operationalstrategy;

    @ColumnDefine(type = "DECIMAL(15,3)",comment = "政策点数")
    private Double policypoints;

}
