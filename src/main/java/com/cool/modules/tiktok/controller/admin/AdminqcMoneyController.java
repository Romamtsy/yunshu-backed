package com.cool.modules.tiktok.controller.admin;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.tiktok.entity.qcMoneyEntity;
import com.cool.modules.tiktok.service.qcMoneyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Map;

/**
 * 千川真实拿点数据
 *
 * 功能说明：
 * - 支持客户名称模糊搜索
 * - 支持 Excel 导入（JSON 格式）
 * - 兼容 CoolAdmin + MyBatis-Flex 旧版架构（无 TableDef）
 */
@Tag(name = "千川真实拿点数据", description = "千川真实拿点数据")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminqcMoneyController extends BaseController<qcMoneyService, qcMoneyEntity> {

    /**
     * 查询初始化（分页 + 搜索条件）
     */
    @Override
    @TokenIgnore
    protected void init(HttpServletRequest request, JSONObject requestParams) {

        // 1. 取 body 里的业务参数
        JSONObject body = requestParams.getJSONObject("body") != null
                ? requestParams.getJSONObject("body")
                : requestParams;

        String customerName = body.getStr("customerName");

        // 2. 构造 QueryWrapper，做查询条件
        com.mybatisflex.core.query.QueryWrapper qw = com.mybatisflex.core.query.QueryWrapper.create();

        if (StrUtil.isNotBlank(customerName)) {
            // 数据库字段：customer_name
            qw.like("customer_name", customerName);
        }

        // 3. 处理排序：CoolAdmin 使用 sort + order
        String order = requestParams.getStr("order");  // 列 prop（customerName / totalGet / 年货节 ...）
        String sort = requestParams.getStr("sort");    // asc / desc（可以不用管，框架自己拼）

        if (StrUtil.isNotBlank(order)) {
            if ("customerName".equals(order)) {
                // 客户名称 → 真字段
                requestParams.set("order", "customer_name");
            } else if ("totalGet".equals(order)) {
                // 总拿点 → 真字段
                requestParams.set("order", "total_get");
            } else {
                String sql =
                        "(CAST(JSON_UNQUOTE(JSON_EXTRACT(incentive_detail, '$.\"" + order + "\"')) AS DECIMAL(18,4)))";

                requestParams.set("order", sql);
            }

        }

        // 4. 把查询条件挂给分页用
        setPageOption(
                createOp()
                        .queryWrapper(qw)
        );
    }




    /**
     * Excel 导入接口
     * 前端传入格式：
     * {
     *   "list": [
     *     { "customerName": "张三", "totalGet": 100, "incentiveDetail": { "A": 10, "B": 20 } },
     *     ...
     *   ]
     * }
     */
    @PostMapping("/importData")
    @TokenIgnore
    public Object importData(@RequestBody Map<String, Object> body) {
        List<Map<String, Object>> list = (List<Map<String, Object>>) body.get("list");
        if (list == null || list.isEmpty()) {
            return Map.of("code", 1001, "message", "导入数据为空");
        }

        Map<String, Object> result = service.importExcelData(list);
        String msg = String.format(
                "导入完成：新增 %s 条，更新 %s 条，跳过 %s 条（共 %s 条）",
                result.getOrDefault("新增", 0),
                result.getOrDefault("更新", 0),
                result.getOrDefault("跳过", 0),
                result.getOrDefault("总计", 0)
        );

        return Map.of("code", 1000, "message", msg, "data", result);
    }
}
