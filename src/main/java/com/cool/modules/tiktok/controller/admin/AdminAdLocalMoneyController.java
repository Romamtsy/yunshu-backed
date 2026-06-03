package com.cool.modules.tiktok.controller.admin;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.tiktok.entity.AdLocalMoneyEntity;
import com.cool.modules.tiktok.service.AdLocalMoneyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.mybatisflex.core.query.QueryWrapper;

import java.util.List;
import java.util.Map;

import static com.cool.modules.tiktok.entity.table.AdLocalMoneyEntityTableDef.AD_LOCAL_MONEY_ENTITY;

/**
 * 抖音-AD本地推真实拿点数据
 *
 * 搜索字段约定（与前端 <cl-search> 保持一致）：
 * - customerName: 模糊
 * - platform:     精确
 * - getMoney:     数值下限（>=）
 * - cost:         数值下限（>=）
 * - startDate/endDate: 作用于 create_time 的范围过滤（>= / <=）
 */
@Tag(name = "抖音-AD本地推真实拿点数据", description = "抖音-AD本地推真实拿点数据")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminAdLocalMoneyController extends BaseController<AdLocalMoneyService, AdLocalMoneyEntity> {

    /**
     * 这里按你们目前工程的风格：在 init(...) 里通过 setPageOption(createOp()) 配置分页查询。
     */
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        // 有些工程会把 body 再包一层，这里做一下兼容处理：
        JSONObject params = requestParams.getJSONObject("body") != null
                ? requestParams.getJSONObject("body")
                : requestParams;

        // ===== 手工补充范围/数值等复杂条件到 QueryWrapper =====
        QueryWrapper qw = QueryWrapper.create();

        // 客户名称（模糊）——这里既在 keyWordLikeFields 放了字段，也放一层兜底
        String customerName = params.getStr("customerName");
        if (StrUtil.isNotBlank(customerName)) {
            qw.like(AD_LOCAL_MONEY_ENTITY.CUSTOMER_NAME.getName(), customerName);
        }

        // 平台（精确）
        String platform = params.getStr("platform");
        if (StrUtil.isNotBlank(platform)) {
            qw.eq(AD_LOCAL_MONEY_ENTITY.PLATFORM.getName(), platform);
        }

        // 拿点下限（>=）
        Number minGetMoney = params.getByPath("getMoney", Number.class);
        if (minGetMoney != null) {
            qw.ge(AD_LOCAL_MONEY_ENTITY.GET_MONEY.getName(), minGetMoney);
        }

        // 消耗下限（>=）
        Number minCost = params.getByPath("cost", Number.class);
        if (minCost != null) {
            qw.ge(AD_LOCAL_MONEY_ENTITY.COST.getName(), minCost);
        }

        // 时间范围：前端已把 createTime 拆成 startDate / endDate（YYYY-MM-DD）
        String startDate = params.getStr("startDate");
        if (StrUtil.isNotBlank(startDate)) {
            qw.ge(AD_LOCAL_MONEY_ENTITY.CREATE_TIME.getName(), startDate);
        }
        String endDate = params.getStr("endDate");
        if (StrUtil.isNotBlank(endDate)) {
            qw.le(AD_LOCAL_MONEY_ENTITY.CREATE_TIME.getName(), endDate);
        }

        // ===== 交给框架的分页选项 =====
        setPageOption(
                createOp()
                        // 等值匹配字段（框架自动识别 eq），这里放 platform
                        .fieldEq(AD_LOCAL_MONEY_ENTITY.PLATFORM)

                        // 关键字模糊字段（当你传 keyword/keywords 时会生效）
                        // 这里放 customer_name，和上面兜底的 like 不冲突
                        .keyWordLikeFields(AD_LOCAL_MONEY_ENTITY.CUSTOMER_NAME)

                        // 额外注入我们自定义的范围/数值条件
                        .queryWrapper(qw)

                // 可选：默认排序（倒序）
                // .orderBy(AD_LOCAL_MONEY_ENTITY.CREATE_TIME.desc())
        );
    }

    // ================= 自定义导入接口，保持你的原实现 =================

    /** 导入请求体：用于接收前端传过来的 list（Excel -> JSON） */
    public static class ImportRequest {
        private List<AdLocalMoneyEntity> list;
        public List<AdLocalMoneyEntity> getList() { return list; }
        public void setList(List<AdLocalMoneyEntity> list) { this.list = list; }
    }

    /**
     * 批量导入数据
     * 请求示例：
     * POST /admin/tiktok/ad/local/money/importData
     * { "list": [ { "customerName": "A", "getMoney": 100, "cost": 200, "rebateRate": "10%", "platform": "TikTok" } ] }
     */
    @PostMapping("/importData")
    @TokenIgnore
    public Map<String, Object> importData(@RequestBody ImportRequest req) {
        return service.importData(req.getList());
    }





}
