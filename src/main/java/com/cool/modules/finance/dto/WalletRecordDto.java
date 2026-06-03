package com.cool.modules.finance.dto;

import lombok.Data;

@Data
public class WalletRecordDto {

    private String createTime;
    private Long remitterId;
    private String remitterName;
    private Long payeeId;
    private String payeeName;
    private Double amount;
    private String status;
    private String finishTime;
    private String platform;
    private String transferType;
}
