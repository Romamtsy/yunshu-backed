package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Map;

@Getter
@Setter
@Table(value = "xhs_real_achievement", comment = "小红书-真实拿点")
public class RealAchievementEntity extends BaseEntity<RealAchievementEntity> {


    /* ========== 主键维度：最核心的统计维度 ========== */

    @ColumnDefine(comment = "所属双月，例如 9-10双月")
    private String period;

    /* ========== 真实参与计算的字段（固定字段） ========== */

    @ColumnDefine(comment = "总体返点金额（真实计算字段）", type = "DECIMAL(15,2)")
    private BigDecimal totalRebateAmount;

    /* ========== 展示用的动态列（Excel 导入 / 展示 / 导出） ========== */

    @ColumnDefine(comment = "展示扩展字段（动态 JSON）", type = "JSON")
    private String extra;

}
