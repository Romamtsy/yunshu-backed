package com.cool.modules.cy.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "cy_mimic", comment = "策源-文案组合表")
public class CyMimicEntity extends BaseEntity<CyMimicEntity> {

    @ColumnDefine(comment = "关键字")
    private String keywords;

    @ColumnDefine(comment = "任务ID")
    private String taskId;

    @ColumnDefine(comment = "原脚本",length = 2048)
    private String oldContent;

    @ColumnDefine(comment = "新脚本",length = 2048)
    private String newContent;

    @ColumnDefine(comment = "创作方式")
    private String createType;

    @ColumnDefine(comment = "产品名称")
    private String productName;

    @ColumnDefine(comment = "主要产品信息",length = 1024)
    private String productDetailMain;

    @ColumnDefine(comment = "次要产品信息",length = 1024)
    private String productDetailInfer;

    @ColumnDefine(comment = "机制",length = 1024)
    private String productMechanism;

    @ColumnDefine(comment = "限制",length = 1024)
    private String limit;

    @ColumnDefine(comment = "人群",length = 1024)
    private String people;

    @ColumnDefine(comment = "场景",length = 1024)
    private String sence;

}
