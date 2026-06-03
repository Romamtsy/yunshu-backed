package com.cool.modules.policy.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.PageResult;
import com.cool.core.request.R;
import com.cool.modules.account.service.AccountMonitorService;
import com.cool.modules.account.vo.AccountMonitorMonthVo;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.metamodel.entity.MetamodelAttributeEntity;
import com.cool.modules.policy.entity.PolicyEntity;
import com.cool.modules.policy.service.PolicyService;
import com.cool.modules.policy.vo.PolicyVo;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import io.micrometer.common.util.StringUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static com.cool.modules.metadata.entity.table.MetadataInfoEntityTableDef.METADATA_INFO_ENTITY;
import static com.cool.modules.policy.entity.table.PolicyEntityTableDef.POLICY_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.column;

/**
 * 返点政策
 */
@Tag(name = "返点政策", description = "返点政策")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminPolicyController extends BaseController<PolicyService, PolicyEntity> {
    private PolicyService policyService;

    public AdminPolicyController(PolicyService policyService) {
        this.policyService  = policyService;
    }

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
    }

    /**
     * 新增-重写
     * <p>
     * // * @param t 实体对象
     */
    @Operation(summary = "新增-重写", description = "新增信息，对应后端的实体类")
    @PostMapping("/add")
    protected R add(@RequestAttribute() JSONObject requestParams) {
        String advertiserId = requestParams.getStr("advertiserId");
        String accountType = requestParams.getStr("accountType");

        // 构建查询条件
        QueryWrapper queryWrapper = new QueryWrapper();

        // 添加查询条件
        if (StringUtils.isNotBlank(advertiserId))  {
            queryWrapper.eq("advertiser_id",  advertiserId);
        }
        if (StringUtils.isNotBlank(accountType))  {
            queryWrapper.eq("account_type",  accountType);
        }

        // 执行查询
        List<PolicyEntity> policyEntityList = policyService.list(queryWrapper);

        // 检查是否已存在记录
        if (!policyEntityList.isEmpty())  {
            return R.error(" 已存在相同 广告主+账户类型 配置，请勿重复添加");
        }

        return super.add(requestParams);
    }

    @PostMapping("/policyPage")
    @Operation(summary = "客户政策管理-分页", description = "客户政策管理-分页")
    public R<PageResult<PolicyVo>> policyPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 99999;
        }
        Page pageResult = policyService.policyPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @GetMapping("/getAdvertiser")
    @Operation(summary = "获取广告主元数据", description = "获取广告主元数据")
    public R<List<PolicyVo>> getAdvertiser() throws Exception {

        return R.ok(policyService.getAdvertiser());
    }

    @PostMapping("/policyDataInitialization")
    @Operation(summary = "政策数据初始化", description = "政策数据初始化")
    @TokenIgnore
    public R saveAccountDay() throws Exception {
        policyService.policyDataInitialization();
        return R.ok();
    }

    @PostMapping("/policyLongTimeCreate")
    @Operation(summary = "长期政策自动创建", description = "长期政策自动创建")
    @TokenIgnore
    public R policyLongTimeCreate() throws Exception {
        policyService.policyLongTimeCreate();
        return R.ok();
    }

}