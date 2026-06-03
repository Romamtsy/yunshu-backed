package com.cool.modules.x2.controller.admin;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.metamodel.entity.MetamodelAttributeEntity;
import com.cool.modules.metamodel.service.MetamodelAttributeService;
import com.cool.modules.x2.entity.AdIndustryMatchEntity;
import com.cool.modules.x2.service.AdIndustryMatchService;
import com.mybatisflex.core.query.QueryWrapper;
import io.micrometer.common.util.StringUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Date;
import java.util.List;

import static com.cool.modules.metadata.entity.table.MetadataInfoEntityTableDef.METADATA_INFO_ENTITY;
import static com.cool.modules.x2.entity.table.AdIndustryMatchEntityTableDef.AD_INDUSTRY_MATCH_ENTITY;

/**
 * 小红书x2-行业匹配
 */
@Tag(name = "小红书x2-行业匹配", description = "小红书x2-行业匹配")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminAdIndustryMatchController extends BaseController<AdIndustryMatchService, AdIndustryMatchEntity> {

    private AdIndustryMatchService adIndustryMatchService;

    public AdminAdIndustryMatchController( AdIndustryMatchService adIndustryMatchService) {
        this.adIndustryMatchService  = adIndustryMatchService;
    }


    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        setPageOption(createOp()
                .fieldEq(AD_INDUSTRY_MATCH_ENTITY.INDUSTRY));
    }

    /**
     * 新增-重写
     * <p>
     * // * @param t 实体对象
     */
    @Operation(summary = "新增-重写", description = "新增信息，对应后端的实体类")
    @PostMapping("/add")
    protected R add(@RequestAttribute() JSONObject requestParams) {
        String firstAdIndustryName = requestParams.getStr("firstAdIndustryName");
        String secondAdIndustryName = requestParams.getStr("secondAdIndustryName");
        String industry = requestParams.getStr("industry");

        // 构建查询条件
        QueryWrapper queryWrapper = new QueryWrapper();

        // 添加三个查询条件
        queryWrapper.eq("first_ad_industry_name",  firstAdIndustryName);
        queryWrapper.eq("second_ad_industry_name",  secondAdIndustryName);
        queryWrapper.eq("industry",  industry);

        // 执行查询
        List<AdIndustryMatchEntity> metamodelAttributeEntity = adIndustryMatchService.list(queryWrapper);

        // 检查是否已存在记录
        if (!metamodelAttributeEntity.isEmpty())  {
            return R.error(" 已存在相同配置，请勿重复添加");
        }

        return super.add(requestParams);
    }

    /**
     * 修改-重写
     *
     * @param t 修改对象
     */
    @Operation(summary = "修改", description = "根据ID修改")
    @PostMapping("/update")
    protected R update(@RequestBody AdIndustryMatchEntity t, @RequestAttribute() JSONObject requestParams) {
        String firstAdIndustryName = requestParams.getStr("firstAdIndustryName");
        String secondAdIndustryName = requestParams.getStr("secondAdIndustryName");
        String industry = requestParams.getStr("industry");

        // 构建查询条件
        QueryWrapper queryWrapper = new QueryWrapper();

        // 添加三个查询条件
        queryWrapper.eq("first_ad_industry_name",  firstAdIndustryName);
        queryWrapper.eq("second_ad_industry_name",  secondAdIndustryName);
        queryWrapper.eq("industry",  industry);

        // 执行查询
        List<AdIndustryMatchEntity> metamodelAttributeEntity = adIndustryMatchService.list(queryWrapper);

        // 检查是否已存在记录
        if (!metamodelAttributeEntity.isEmpty())  {
            return R.error(" 已存在相同配置，请勿重复添加");
        }

        Long id = t.getId();
        JSONObject info = JSONUtil.parseObj(JSONUtil.toJsonStr(service.getById(id)));
        requestParams.forEach(info::set);
        info.set("updateTime", new Date());
        service.update(requestParams, JSONUtil.toBean(info, currentEntityClass()));
        return R.ok();
    }
}