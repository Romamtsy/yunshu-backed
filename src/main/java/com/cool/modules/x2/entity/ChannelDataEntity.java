package com.cool.modules.x2.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_channel_data", comment = "小红书x2-渠道数据")
public class ChannelDataEntity extends BaseEntity<ChannelDataEntity> {

    @ColumnDefine(comment = "日期")
    private String date;

    @ColumnDefine(comment = "模块")
    private String moduleJson;

    @ColumnDefine(comment = "指标")
    private String subModuleJson;


}
