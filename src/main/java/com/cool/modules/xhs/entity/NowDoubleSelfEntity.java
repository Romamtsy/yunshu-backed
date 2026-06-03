package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
@Table(value = "xhs_Double_Self", comment = "小红书-双月自运营率表")
public class NowDoubleSelfEntity extends BaseEntity<NowDoubleSelfEntity> {


    @ColumnDefine(comment = "所属平台")
    private String platform;

    @ColumnDefine(comment = "子账户名称")
    private String subAccountName;

    @ColumnDefine(comment = "子账户ID")
    private String subAccountId;

    @ColumnDefine(comment = "广告主主体名称")
    private String advertiserName;

    @ColumnDefine(comment = "所属双月")
    private String belongMonth;

    @ColumnDefine(comment = "统计周期")
    private String operateTime;

    @ColumnDefine(comment = "自运营操作数")
    private Integer selfOperateCount;

    @ColumnDefine(comment = "总操作数")
    private Integer totalOperateCount;

    @ColumnDefine(comment = "自运营率")
    private BigDecimal  selfOperateRate;

    @ColumnDefine(comment = "消耗")
    private BigDecimal  consume;

    @ColumnDefine(comment = "消耗占比")
    private BigDecimal  consumeRate;

    @ColumnDefine(comment = "标签")
    private String tag;

    @ColumnDefine(comment = "二代名称")
    private String secondLevelName;

    @ColumnDefine(comment = "内部操作数")
    private Integer internalOperateCount;

    @ColumnDefine(comment = "使用率")
    private BigDecimal usageRate;


}
