package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_bimonth_goal", comment = "小红书-双月目标配置")
public class BimonthlyGoalEntity extends BaseEntity<BimonthlyGoalEntity> {



    @ColumnDefine(comment = "双月名称")
    private String bimonth_period;

    @ColumnDefine(comment = "业绩目标")
    private String target_amount;




}
