package com.cool.modules.x2.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.mybatisflex.annotation.Column;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Table(value = "xhs_pgy_note_detail", comment = "小红书-蒲公英笔记合作数据")
public class PgyNoteDetailEntity extends BaseEntity<PgyNoteDetailEntity> {

    @ColumnDefine(comment = "笔记ID")
    private String noteId;

    @ColumnDefine(comment = "笔记标题")
    private String noteTitle;

    @ColumnDefine(comment = "发布时间")
    @Schema(title = "日期", description = "格式：`yyyy-mm-dd`")
    private String notePublishTime;

    @ColumnDefine(comment = "SPU名称")
    private String spuName;

    @ColumnDefine(comment = "达人名称")
    private String kolNickName;

    @ColumnDefine(comment = "博主报价")
    private BigDecimal kolPrice;

    @ColumnDefine(comment = "服务费金额")
    private BigDecimal totalPlatformPrice;

    @ColumnDefine(comment = "合作类型")
    private String cooperateType;

    @ColumnDefine(comment = "笔记类型")
    private String noteType;

    @ColumnDefine(comment = "阅读数")
    private Integer readNum;

    @ColumnDefine(comment = "点赞数")
    private Integer likeNum;

    @ColumnDefine(comment = "评论数")
    private Integer cmtNum;

    @ColumnDefine(comment = "分享数")
    private Integer shareNum;

    @ColumnDefine(comment = "收藏数")
    private Integer collectNum;

    // -----------------------------统计数据------------------------------------

    @ColumnDefine(comment = "所属双月")
    private String twoMonth;

    @ColumnDefine(comment = "单笔记消耗")
    private BigDecimal oneNoteCost;

    @ColumnDefine(comment = "单SPU消耗")
    private BigDecimal oneSpuCost;

}
