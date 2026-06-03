package com.cool.modules.finance.controller.admin;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.finance.dto.SharedWalletDto;
import com.cool.modules.finance.entity.FinancialRecordsEntity;
import com.cool.modules.finance.service.FinancialRecordsService;
import com.cool.modules.finance.service.impl.FinancialRecordsServiceImpl;
import com.cool.modules.tiktok.entity.AdLocalMoneyEntity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;
import static com.cool.modules.finance.entity.table.FinancialRecordsEntityTableDef.FINANCIAL_RECORDS_ENTITY;

/**
 * 财务-财务记录
 */
@Slf4j
@Tag(name = "财务-财务记录", description = "财务-财务记录")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminFinancialRecordsController extends BaseController<FinancialRecordsService, FinancialRecordsEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
//        // 初始化逻辑
//        setPageOption(createOp()
//                .fieldEq(FINANCIAL_RECORDS_ENTITY.RECORD_STATUS,FINANCIAL_RECORDS_ENTITY.DATA_TYPE,FINANCIAL_RECORDS_ENTITY.CLASSIFY)
//                .keyWordLikeFields(FINANCIAL_RECORDS_ENTITY.PAYEE_ACCOUNT_NAME));
    }

    @PostMapping("/createByVl")
    @Operation(summary = "财务-千问VL识别财务数据", description = "财务-千问VL识别财务数据")
    @TokenIgnore
    public R createByVl(@RequestBody com.alibaba.fastjson2.JSONObject requestParams) {
        try {
            FinancialRecordsEntity entity = service.createByVl(requestParams);
            return R.ok(entity);
        } catch (Exception e) {
            log.error("千问VL识别失败: {}", e.getMessage(), e);
            return R.error("同步失败：" + e.getMessage());
        }
    }

    @PostMapping("/batchCreateByVl")
    @Operation(summary = "财务-千问VL识别财务数据-批量", description = "财务-千问VL识别财务数据-批量")
    @TokenIgnore
    public R batchCreateByVl(@RequestBody com.alibaba.fastjson2.JSONObject  requestParams) {


        com.alibaba.fastjson2.JSONArray images = requestParams.getJSONArray("images");

        if (images == null || images.isEmpty()) {
            return R.error("图片列表不能为空");
        }

        List<FinancialRecordsEntity> successList = new ArrayList<>();
        List<com.alibaba.fastjson2.JSONObject> errorList = new ArrayList<>();

        for (int i = 0; i < images.size(); i++) {
            com.alibaba.fastjson2.JSONObject imgParams = images.getJSONObject(i);
            try {
                FinancialRecordsEntity entity = service.createByVl(imgParams);
                successList.add(entity);
            } catch (Exception e) {
                com.alibaba.fastjson2.JSONObject err = new com.alibaba.fastjson2.JSONObject();
                err.put("index", i);
                err.put("imageUrl", imgParams.getString("imageUrl"));
                err.put("error", e.getMessage());
                errorList.add(err);
            }
        }
        return R.ok(successList);
    }

    @PostMapping("/createByExcel")
    @Operation(summary = "财务-Excel识别财务数据", description = "财务-Excel识别财务数据")
    @TokenIgnore
    public R createByExcel(@RequestBody List<FinancialRecordsEntity> financialRecordsEntityList) {
        try {
          FinancialRecordsServiceImpl.ExcelImportResult result = service.createByExcel(financialRecordsEntityList);
            return R.ok(result);
        } catch (Exception e) {
            log.error("Excel识别失败: {}", e.getMessage(), e);
            return R.error("同步失败：" + e.getMessage());
        }
    }

    @PostMapping("/createByBatch")
    @Operation(summary = "财务-Excel识别财务数据", description = "财务-Excel识别财务数据")
    @TokenIgnore
    public R createByBatch(@RequestBody List<FinancialRecordsEntity> financialRecordsEntityList) {
        try {
            FinancialRecordsServiceImpl.ExcelImportResult result = service.createByBatch(financialRecordsEntityList);
            return R.ok(result);
        } catch (Exception e) {
            log.error("Excel识别失败: {}", e.getMessage(), e);
            return R.error("同步失败：" + e.getMessage());
        }
    }

}