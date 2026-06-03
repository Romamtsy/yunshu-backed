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
@Table(value = "cy_base", comment = "策源-文案基础表")
public class CyBaseEntity extends BaseEntity<CyBaseEntity> {

    @ColumnDefine(comment = "关键字")
    private String keywords;

    @ColumnDefine(comment = "任务ID")
    private String taskId;

    @ColumnDefine(comment = "账户ID")
    private Long accountId;

    @ColumnDefine(comment = "第一行业")
    private String firstIndustryName;

    @ColumnDefine(comment = "第二行业")
    private String secondIndustryName;

    @ColumnDefine(comment = "内容",length = 1024)
    private String content;

    @ColumnDefine(comment = "分享地址",length = 1024)
    private String shareAds;

    @ColumnDefine(comment = "视频地址",length = 1024)
    private String videoAds;

    @ColumnDefine(comment = "属性值集合", length=4096)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private JSONObject attributes;

    @ColumnDefine(comment = "备注")
    private String remarks;



}
