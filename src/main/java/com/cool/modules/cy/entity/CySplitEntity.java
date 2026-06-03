package com.cool.modules.cy.entity;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "cy_split", comment = "策源-文案拆分表")
public class CySplitEntity extends BaseEntity<CySplitEntity> {

    @ColumnDefine(comment = "关键字")
    private String keywords;

    @ColumnDefine(comment = "任务ID")
    private String taskId;

    @ColumnDefine(comment = "原脚本",length = 1024)
    private String content;

    @ColumnDefine(comment = "前三秒",length = 1024)
    private String threeSeconds;

    @ColumnDefine(comment = "正文",length = 1024)
    private String mainText;

    @ColumnDefine(comment = "促单话术",length = 1024)
    private String promotion;

    @ColumnDefine(comment = "仿写前三秒",length = 1024)
    private String iThreeSeconds;

    @ColumnDefine(comment = "仿写正文",length = 1024)
    private String iMainText;

    @ColumnDefine(comment = "仿写促单话术",length = 1024)
    private String iPromotion;

}
