package com.cool.modules.policy.entity;

import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.cool.modules.policy.entity.util.AdvancePayment;
import com.cool.modules.policy.entity.util.Rebate;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Table(value = "qw_wei_policy", comment = "政策管理_趣为")
public class PolQuWeiEntity extends BaseEntity<PolQuWeiEntity> {

    @ColumnDefine(comment = "广告主id")
    private Long advertiserId;

    // ==========================================
    // ⬇️ 新增：从原 metadata_info 迁移过来的客户基础字段
    // ==========================================

    @ColumnDefine(comment = "广告主名称", length = 200)
    private String advertiserName;

    @ColumnDefine(comment = "集团名称/简称", length = 100)
    private String abbreviation;

    @ColumnDefine(comment = "开户时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime openDate;

    @ColumnDefine(comment = "商务人员", length = 50)
    private String businessman;

    @ColumnDefine(comment = "标签", length = 50)
    private String tag;

    @ColumnDefine(comment = "是否千川品牌库", length = 10)
    private String isQianchuan;

    @ColumnDefine(comment = "AM", length = 50)
    private String am;

    @ColumnDefine(comment = "客户等级", length = 50)
    private String advertiserLevel;

    @ColumnDefine(comment = "合作状态", length = 50)
    private String cooperationStatus;

    @ColumnDefine(comment = "充值方式", length = 50)
    private String payMethods;

    @ColumnDefine(comment = "二代 - 名称", length = 100)
    private String secondName;

    // ==========================================
    // ⬆️ 新增客户基础字段结束
    // ==========================================

    @ColumnDefine(comment = "账户类型")
    private String accountType;

    @ColumnDefine(comment = "默认返点")
    private Double defaultRebate;

    @ColumnDefine(comment = "现有返点", length=1024)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebate;

    @ColumnDefine(comment = "现有返点-A", length=1024)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebateA;

    @ColumnDefine(comment = "现有返点-B", length=1024)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebateB;

    @ColumnDefine(comment = "垫付款类型", type = "LONGTEXT")
    @Column(typeHandler = Fastjson2TypeHandler.class)
    private List<AdvancePayment> advancePayment;

    @ColumnDefine(comment = "是否长期 0-否，1-是",defaultValue = "1")
    private Integer isLongTime;

    @ColumnDefine(comment = "备注", length = 500)
    private String remark;

}
