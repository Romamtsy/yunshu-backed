package com.cool.modules.x2.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 解绑笔记监控详情
 */
@Data
@Schema(description = "解绑笔记监控详情")
public class UnbindNotePageVo extends BaseEntity<UnbindNotePageVo> {

    @Schema(description = "所属双月")
    private String doubleMonth;

    @Schema(description = "笔记ID")
    private String noteId;

    @Schema(description = "笔记标题")
    private String noteTitle;

    @Schema(description = "关联客户主体名称")
    private String brandCompanyName;

    @Schema(description = "子账号ID")
    private String virtualSellerId;

    @Schema(description = "子账号名称")
    private String virtualSellerName;

    @Schema(description = "负责人")
    private String person;

    @Schema(description = "绑定情况")
    private String bindingStatus;

    @Schema(description = "绑定日期")
    private LocalDate bindingDate;

    @Schema(description = "笔记绑定审核状态")
    private String bindingReviewStatus;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "通知客户情况")
    private String customersSituation;

    @Schema(description = "确认结果反馈")
    private String result;

    @Schema(description = "笔记双月总消耗")
    private BigDecimal noteCostAll;

    @Schema(description = "笔记数（聚合统计）")
    private Integer noteCount;

}
