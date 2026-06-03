package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.SelfEntity;

import java.time.LocalDate;

/**
 * 小红书-子账户操作记录表
 *
 */
public interface SelfService extends BaseService<SelfEntity> {

    /**
     * 首次全量拉取乘风平台的操作记录（从 2025-09-01 到 昨天）
     */
    int syncAllChengfengRecords();

    /**
     * 每日增量拉取乘风平台【昨天】的操作记录
     */
    int syncYesterdayChengfengRecords();


    // ================== 聚光平台 ==================

    /**
     * 首次全量拉取聚光平台的操作记录（从 2025-09-01 到 昨天）
     */
    int syncAllJuguangRecords();

    /**
     * 每日增量拉取聚光平台【昨天】的操作记录
     */
    int syncYesterdayJuguangRecords();

    /**
     * 补齐乘风所有子账户缺失天数
     */
    int fixMissingChengfeng();

    /**
     * 补齐聚光所有子账户缺失天数
     */
    int fixMissingJuguang();


    /**
     * 每日增量拉取聚光平台【指定日期】的操作记录
     */
    int syncChengfengByRange(LocalDate start, LocalDate end);


    /**
     * 每日增量拉取乘风平台【指定日期】的操作记录
     */
    int syncJuguangByRange(LocalDate start, LocalDate end);


    /**
     * 乘风平台：单个子账户补齐所有缺失日期
     */
    int fixMissingChengfengBySubAccount(String virtualSellerId);

    /**
     * 聚光平台：单个广告主补齐所有缺失日期
     */
    int fixMissingJuguangByAdvertiser(Long advertiserId);



}
