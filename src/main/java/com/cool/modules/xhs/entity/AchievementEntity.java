package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Table(value = "xhs_achievement", comment = "小红书-预估拿点")
public class AchievementEntity extends BaseEntity<AchievementEntity> {


    /* ========== 主键维度 ========== */

    @ColumnDefine(comment = "所属双月")
    private String cycle;

    @ColumnDefine(comment = "模块")
    private String module;

    @ColumnDefine(comment = "类型")
    private String type;

    /* ========== 可人工编辑的数据（策略部分） ========== */


    @ColumnDefine(comment = "固定点位",type = "DOUBLE(10,5)")
    private Double fixedRate;

    @ColumnDefine(comment = "实际点位",type = "DOUBLE(10,5)")
    private Double pointRate;


    @ColumnDefine(comment = "业绩目标",type = "DECIMAL(15,2)")
    private BigDecimal  targetAmount;

    /* ========== 系统自动计算的数据（结果部分） ========== */

    @ColumnDefine(comment = "基数",type = "DECIMAL(15,2)")
    private BigDecimal  baseAmount;

    @ColumnDefine(comment = "金额",type = "DECIMAL(15,2)")
    private BigDecimal  money;

    @ColumnDefine(comment = "实际业绩达成",type = "DECIMAL(15,2)")
    private BigDecimal  actualAmount;

    @ColumnDefine(comment = "完成率",type = "DOUBLE(10,5)")
    private Double completionRate;



}
