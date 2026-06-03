package com.cool.modules.riskcontrol.service;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.modules.account.vo.AccountMonitorMonthVo;
import com.cool.modules.riskcontrol.entity.RiskControlInfoEntity;
import com.cool.modules.riskcontrol.vo.RiskControlVo;
import com.mybatisflex.core.paginate.Page;

/**
 * 风控管理-内容管理
 */
public interface RiskControlInfoService extends BaseService<RiskControlInfoEntity> {
    /**
     * 广告素材预审
     * @return
     */
    void openMaterialAudit() throws Exception;

    /**
     * 广告素材预审结果
     * @return
     */
    void auditResults() throws Exception;

    /**
     * 获取违规积分
     * @return
     */
    void getScoreTotal() throws Exception;

    /**
     * 素材AM-分页
     * @return
     */
    Page riskControlAmPage(JSONObject requestParams, Page<RiskControlVo> page);

    /**
     * 素材巡审-分页
     * @return
     */
    Page riskControlReviewPage(JSONObject requestParams, Page<RiskControlVo> page);

    /**
     * 公司本地素材-分页
     * @return
     */
    Page riskControlCompanyPage(JSONObject requestParams, Page<RiskControlVo> page);


    void getCreateTime();

}
