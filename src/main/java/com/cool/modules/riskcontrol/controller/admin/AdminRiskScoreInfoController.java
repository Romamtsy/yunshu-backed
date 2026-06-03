package com.cool.modules.riskcontrol.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.PageResult;
import com.cool.core.request.R;
import com.cool.modules.riskcontrol.entity.RiskScoreInfoEntity;
import com.cool.modules.riskcontrol.service.RiskControlInfoService;
import com.cool.modules.riskcontrol.service.RiskScoreInfoService;
import com.cool.modules.riskcontrol.vo.RiskControlVo;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;

import static com.cool.modules.riskcontrol.entity.table.RiskScoreInfoEntityTableDef.RISK_SCORE_INFO_ENTITY;

/**
 * 风控管理-内容管理
 */
@Tag(name = "风控管理-内容管理", description = "风控管理-内容管理")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminRiskScoreInfoController extends BaseController<RiskScoreInfoService, RiskScoreInfoEntity> {

    private RiskScoreInfoService riskScoreInfoService;

    public AdminRiskScoreInfoController(RiskScoreInfoService riskScoreInfoService) {
        this.riskScoreInfoService  = riskScoreInfoService;
    }

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        if (requestParams.getJSONObject("body").get("isAm").equals("1")){
            setPageOption(createOp()
                    .fieldEq(RISK_SCORE_INFO_ENTITY.DATA_TYPE,RISK_SCORE_INFO_ENTITY.VIOLATION_TYPE,RISK_SCORE_INFO_ENTITY.VIOLATION_STATE)
                    .keyWordLikeFields(RISK_SCORE_INFO_ENTITY.ID,RISK_SCORE_INFO_ENTITY.ACCOUNT_NAME,RISK_SCORE_INFO_ENTITY.ADVERTISER_NAME)
                    .queryWrapper(QueryWrapper.create().ne("review_type","2")));
        }else {
            setPageOption(createOp()
                    .fieldEq(RISK_SCORE_INFO_ENTITY.DATA_TYPE,RISK_SCORE_INFO_ENTITY.VIOLATION_TYPE,RISK_SCORE_INFO_ENTITY.VIOLATION_STATE)
                    .keyWordLikeFields(RISK_SCORE_INFO_ENTITY.ID,RISK_SCORE_INFO_ENTITY.ACCOUNT_NAME,RISK_SCORE_INFO_ENTITY.ADVERTISER_NAME)
                   );
        }

    }

}