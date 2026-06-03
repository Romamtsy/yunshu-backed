package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "adlocal_getmoney", comment = "AD本地推真实拿点数据")
public class AdLocalMoneyEntity extends BaseEntity<AdLocalMoneyEntity> {

    /** 客户名称 */
    @ColumnDefine(comment = "客户名称")
    private String customerName;

    /** 拿点金额 */
    @ColumnDefine(type = "DECIMAL(18,2)",comment = "拿点")
    private Double getMoney;

    /** 消耗金额 */
    @ColumnDefine(type = "DECIMAL(18,2)",comment = "消耗")
    private Double cost;

    /** 返点获得率（百分比形式，例如18.71%） */
    @ColumnDefine(comment = "返点获得率")
    private String rebateRate;

    /** 平台类型（如 AD、本地推、千川等） */
    @ColumnDefine(comment = "平台")
    private String platform;

}
