package com.cool.modules.riskcontrol.entity;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;

@Getter
@Setter
@Table(value = "risk_control_info", comment = "风控/预审素材")
public class RiskControlInfoEntity extends BaseEntity<RiskControlInfoEntity> {

    @ColumnDefine(comment = "视频ID")
    private String videoId;

    @ColumnDefine(comment = "素材ID")
    private Long materialId;

    @ColumnDefine(comment = "素材创建时间")
    private Date materialCreateTime;

    @ColumnDefine(comment = "审核ID")
    private String reviewId;

    @ColumnDefine(comment = "计划ID")
    private Long planId;

    @ColumnDefine(comment = "账户ID")
    private Long accountId;

    @ColumnDefine(comment = "账户类型")
    private String accountType;

    @ColumnDefine(comment = "属性值集合", length=4096)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private JSONObject attributes;

    @ColumnDefine(comment = "审核结果",defaultValue = "UNREVIEWED")
    private String reviewResult;

    @ColumnDefine(comment = "审核建议",length = 2048)
    private String reviewAdvise;

    @ColumnDefine(comment = "巡审状态 0-未审核,1-已审核(通知),2-未审核(不通知)",defaultValue = "0")
    private Integer reviewType;

    @ColumnDefine(comment = "AM状态 0-未审核,1-已处理(已通知),2-已处理(已反馈)",defaultValue = "0")
    private Integer amType;

    @ColumnDefine(comment = "附件",length = 2048)
    private String file;

    @ColumnDefine(comment = "素材违规信息")
    private String violationInfo;

    @ColumnDefine(comment = "备注信息")
    private String remark;

    @ColumnDefine(comment = "客户反馈信息")
    private String cusBackInfo;

    @ColumnDefine(comment = "外键")
    private Long foreignKey;

    @ColumnDefine(comment = "是否历史数据,0:是 1:否")
    private int historicalData;

}
