package com.cool.modules.x2.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 小红书解绑笔记监控（Dashboard）数据实体
 */
@Getter
@Setter
@Table(value = "xhs_unbind_note_detail", comment = "小红书解绑笔记监控详情")
public class UnbindNoteDetailEntity extends BaseEntity<UnbindNoteDetailEntity> {

    @ColumnDefine(comment = "日期")
    private LocalDate dateKey;

    @ColumnDefine(comment = "笔记ID")
    private String noteId;

    @ColumnDefine(comment = "笔记名称")
    private String noteTitle;

    @ColumnDefine(comment = "笔记URL")
    private String noteUrl;

    @ColumnDefine(comment = "子账号名称")
    private String virtualSellerId;

    @ColumnDefine(comment = "子账号名称")
    private String virtualSellerName;

    @ColumnDefine(comment = "关联客户")
    private String brandCompanyName;

    @ColumnDefine(comment = "笔记竞价消耗")
    private BigDecimal cost;

    @ColumnDefine(comment = "负责人")
    private String person;

    @ColumnDefine(comment = "绑定情况")
    private String bindingStatus;

    @ColumnDefine(comment = "绑定日期")
    @Schema(title = "绑定日期", description = "格式：`yyyy-mm-dd`")
    private LocalDate bindingDate;

    @ColumnDefine(comment = "笔记绑定的审核状态")
    private String bindingReviewStatus;

    @ColumnDefine(comment = "备注")
    private String remark;

    @ColumnDefine(comment = "是否需沟通")
    private String isNeedConnect;



    // -----------------------------统计数据------------------------------------

    @ColumnDefine(comment = "所属双月")
    private String twoMonth;

    @ColumnDefine(comment = "笔记双月总消耗", type = "DECIMAL(15,2)")
    private BigDecimal noteCostAll;

}
