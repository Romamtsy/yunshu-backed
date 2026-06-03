package com.cool.modules.finance.service;

import com.cool.core.base.BaseService;
import com.cool.core.request.R;
import com.cool.modules.finance.dto.SharedWalletDto;
import com.cool.modules.finance.entity.SharedWalletEntity;
import com.mybatisflex.core.paginate.Page;

import java.util.List;

/**
 * 财务-共享钱包
 */
public interface SharedWalletService extends BaseService<SharedWalletEntity> {

    void syncAllWalletRecords();


    R importXhsWallet();

    /**
     * 共享钱包 · 业务台账
     *
     * @param platform  平台（QIANCHUAN / LOCAL / AD）
     * @param startDate 开始日期 yyyy-MM-dd
     * @param endDate   结束日期 yyyy-MM-dd
     */
    List<SharedWalletDto> listLedger(
            String platform,
            String startDate,
            String endDate
    );

    Page<SharedWalletDto> arrearsDetailReports(
            Page<SharedWalletDto> page,
            String platform,
            String port,
            String customerName,
            String groupName,
            String startDate,
            String endDate
    );

}
