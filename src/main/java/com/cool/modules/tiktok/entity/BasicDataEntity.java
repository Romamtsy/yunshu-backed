package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Table(value = "tiktok_base_data", comment = "抖音-基础数据表")
public class BasicDataEntity extends BaseEntity<BasicDataEntity> {

    @ColumnDefine(comment = "日期")
    private LocalDate reportDate;

    @ColumnDefine(comment = "年份")
    private Integer year;

    @ColumnDefine(comment = "月份")
    private Integer month;

    @ColumnDefine(comment = "季度")
    private Integer quarter;

    @ColumnDefine(comment = "一年的第几周")
    private Integer weekOfYear;

    // 🌟 新增：所属公司
    @ColumnDefine(comment = "所属公司", length = 50)
    private String companyBelong;

    @ColumnDefine(comment = "广告主名称")
    private String customerName;

    @ColumnDefine(comment = "广告主子账户名称")
    private String accountName;

    @ColumnDefine(comment = "账户ID")
    private Long accountId;

    @ColumnDefine(comment = "父账户ID")
    private Long parentId;

    @ColumnDefine(comment = "广告主ID")
    private Long advertiserId;

    @ColumnDefine(comment = "账户类型")
    private String accountType;

    @ColumnDefine(comment = "一级行业")
    private String firstClass;

    @ColumnDefine(comment = "二级行业")
    private String secondClass;

    @ColumnDefine(comment = "标签")
    private String tag;

    @ColumnDefine(comment = "竞价类别")
    private String biddingCategory;

    @ColumnDefine(type = "DECIMAL(18,2)", comment = "消耗")
    private BigDecimal cost;

    @ColumnDefine(type = "DECIMAL(10,3)", comment = "政策点数")
    private BigDecimal policyRate;

    @ColumnDefine(type = "DECIMAL(18,6)", comment = "预估拿点")
    private BigDecimal estimatedRebate;

    @ColumnDefine(type = "DECIMAL(10,3)", comment = "真实吐点比例")
    private BigDecimal actualRebateRate;

    @ColumnDefine(type = "DECIMAL(18,6)", comment = "真实吐点金额")
    private BigDecimal actualRebateAmount;

    @ColumnDefine(type = "DECIMAL(18,6)", comment = "预估利润")
    private BigDecimal estimatedProfit;
}