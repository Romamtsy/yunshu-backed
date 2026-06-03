package com.cool.modules.finance.entity;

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
@Table(value = "fin_share_wallet", comment = "财务-共享钱包")
public class SharedWalletEntity extends BaseEntity<SharedWalletEntity> {

    @ColumnDefine(comment = "平台")
    private String platform;

    @ColumnDefine(comment = "时间")
    private String dateKey;

    @ColumnDefine(comment = "转账编号")
    private String transferTargetSerial;

    @ColumnDefine(comment = "转出客户名称")
    private String advertiserName;

    @ColumnDefine(comment = "转出账户名称")
    private String accountName;

    @ColumnDefine(comment = "转出账户ID")
    private String accountId;

    @ColumnDefine(comment = "资金类型")
    private String walletType;

    @ColumnDefine(comment = "款项类型")
    private String paymentType;

    @ColumnDefine(comment = "收款客户名称")
    private String payeeCustomerName;

    @ColumnDefine(comment = "收款账户")
    private String receivingAccount;

    @ColumnDefine(comment = "收款账户Id")
    private String receivingAccountId;

    @ColumnDefine(type = "DECIMAL(15,2)",comment = "充值信息")
    private Double recharge;


}
