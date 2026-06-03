package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.SelfEntity;
import com.cool.modules.xhs.service.SelfService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;

import org.springframework.web.bind.annotation.RequestBody;
/**
 * 小红书-子账户操作记录表
 *
 * 已实现：
 *   - 乘风平台（chengfeng）
 *   - 聚光平台（juguang）
 *
 * 提供：
 *   - 同步接口（等任务执行完才返回）
 *   - 异步接口（提交后台任务，接口立即返回）
 */
@Tag(name = "小红书-子账户操作记录表", description = "小红书-子账户操作记录表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminSelfController extends BaseController<SelfService, SelfEntity> {

    private static final Logger log = LoggerFactory.getLogger(AdminSelfController.class);

    @Override
    protected void init(HttpServletRequest request, cn.hutool.json.JSONObject requestParams) {
        // 当前接口无筛选字段，暂不做条件处理
    }

    // ======================================================
    // ===============   乘风平台（Chengfeng）   =============
    // ======================================================

    /**
     * 乘风平台全量同步（同步版本）
     * 调用线程会等待所有日期处理完成后再返回
     */
    @PostMapping("/chengfeng/syncAll")
    @TokenIgnore
    public Object syncChengfengAll() {

        int count = service.syncAllChengfengRecords();

        JSONObject resp = new JSONObject();
        resp.set("message", "乘风平台全量同步完成");
        resp.set("count", count);

        return resp;
    }

    /**
     * 乘风平台昨日同步（同步版本）
     */
    @PostMapping("/chengfeng/syncYesterday")
    @TokenIgnore
    public Object syncChengfengYesterday() {

        int count = service.syncYesterdayChengfengRecords();

        JSONObject resp = new JSONObject();
        resp.set("message", "乘风平台昨日同步完成");
        resp.set("count", count);

        return resp;
    }

    /**
     * 乘风平台全量同步（异步版本）
     *   - 只负责“提交任务”
     *   - 立即返回，不阻塞请求
     *   - 实际同步逻辑依然调用 service.syncAllChengfengRecords()
     */
    @PostMapping("/chengfeng/syncAllAsync")
    @TokenIgnore
    public Object syncChengfengAllAsync() {

        CompletableFuture.runAsync(() -> {
            try {
                log.info("【乘风】[异步] 全量同步任务已提交，开始执行……");
                int count = service.syncAllChengfengRecords();
                log.info("【乘风】[异步] 全量同步任务执行完成，新增 {} 条", count);
            } catch (Exception e) {
                log.error("【乘风】[异步] 全量同步任务执行异常：{}", e.getMessage(), e);
            }
        });

        JSONObject resp = new JSONObject();
        resp.set("message", "乘风平台全量同步任务已提交（后台运行）");
        return resp;
    }

    /**
     * 乘风平台昨日同步（异步版本）
     */
    @PostMapping("/chengfeng/syncYesterdayAsync")
    @TokenIgnore
    public Object syncChengfengYesterdayAsync() {

        CompletableFuture.runAsync(() -> {
            try {
                log.info("【乘风】[异步] 昨日同步任务已提交，开始执行……");
                int count = service.syncYesterdayChengfengRecords();
                log.info("【乘风】[异步] 昨日同步任务执行完成，新增 {} 条", count);
            } catch (Exception e) {
                log.error("【乘风】[异步] 昨日同步任务执行异常：{}", e.getMessage(), e);
            }
        });

        JSONObject resp = new JSONObject();
        resp.set("message", "乘风平台昨日同步任务已提交（后台运行）");
        return resp;
    }


    // ======================================================
    // ===============   聚光平台（Juguang）   ===============
    // ======================================================

    /**
     * 聚光平台首次全量同步（同步）
     */
    @PostMapping("/juguang/syncAll")
    @TokenIgnore
    public Object syncJuguangAll() {

        int count = service.syncAllJuguangRecords();

        JSONObject resp = new JSONObject();
        resp.set("message", "聚光平台全量同步完成");
        resp.set("count", count);

        return resp;
    }

    /**
     * 聚光平台每日增量同步（同步）
     */
    @PostMapping("/juguang/syncYesterday")
    @TokenIgnore
    public Object syncJuguangYesterday() {

        int count = service.syncYesterdayJuguangRecords();

        JSONObject resp = new JSONObject();
        resp.set("message", "聚光平台昨日同步完成");
        resp.set("count", count);

        return resp;
    }

    /**
     * 聚光平台全量同步（异步）
     */
    @PostMapping("/juguang/syncAllAsync")
    @TokenIgnore
    public Object syncJuguangAllAsync() {

        CompletableFuture.runAsync(() -> {
            try {
                log.info("【聚光】[异步] 全量同步任务已提交，开始执行……");
                int count = service.syncAllJuguangRecords();
                log.info("【聚光】[异步] 全量同步任务执行完成，新增 {} 条", count);
            } catch (Exception e) {
                log.error("【聚光】[异步] 全量同步任务执行异常：{}", e.getMessage(), e);
            }
        });

        JSONObject resp = new JSONObject();
        resp.set("message", "聚光平台全量同步任务已提交（后台运行）");
        return resp;
    }

    /**
     * 聚光平台昨日同步（异步）
     */
    @PostMapping("/juguang/syncYesterdayAsync")
    @TokenIgnore
    public Object syncJuguangYesterdayAsync() {

        CompletableFuture.runAsync(() -> {
            try {
                log.info("【聚光】[异步] 昨日同步任务已提交，开始执行……");
                int count = service.syncYesterdayJuguangRecords();
                log.info("【聚光】[异步] 昨日同步任务执行完成，新增 {} 条", count);
            } catch (Exception e) {
                log.error("【聚光】[异步] 昨日同步任务执行异常：{}", e.getMessage(), e);
            }
        });

        JSONObject resp = new JSONObject();
        resp.set("message", "聚光平台昨日同步任务已提交（后台运行）");
        return resp;
    }



    // ======================== 补漏接口 ========================

    /**
     * 乘风平台 · 补漏所有缺失日期
     */
    @PostMapping("/chengfeng/fixMissing")
    @TokenIgnore
    public Object fixChengfengMissing() {

        int count = service.fixMissingChengfeng();

        JSONObject resp = new JSONObject();
        resp.set("message", "乘风平台补漏完成");
        resp.set("count", count);

        return resp;
    }

    /**
     * 聚光平台 · 补漏所有缺失日期
     */
    @PostMapping("/juguang/fixMissing")
    @TokenIgnore
    public Object fixJuguangMissing() {

        int count = service.fixMissingJuguang();

        JSONObject resp = new JSONObject();
        resp.set("message", "聚光平台补漏完成");
        resp.set("count", count);

        return resp;
    }


    /**
     * 乘风平台 · 指定日期区间补拉（例：补 2025-11-28）
     * 请求 JSON：
     *   {
     *     "startDate": "2025-11-28",
     *     "endDate": "2025-11-28"
     *   }
     */
    @PostMapping("/chengfeng/syncRange")
    @TokenIgnore
    public Object syncChengfengRange(@RequestBody cn.hutool.json.JSONObject params) {

        // ⭐ Hutool 的 getStr()
        String startStr = params.getStr("startDate");
        String endStr = params.getStr("endDate");

        LocalDate start = LocalDate.parse(startStr);
        LocalDate end = LocalDate.parse(endStr);

        int count = service.syncChengfengByRange(start, end);

        cn.hutool.json.JSONObject resp = new cn.hutool.json.JSONObject();
        resp.set("message", "乘风平台区间补拉完成");
        resp.set("count", count);

        return resp;
    }


    /**
     * 聚光平台 · 指定日期区间补拉（例：补 2025-11-28）
     */
    @PostMapping("/juguang/syncRange")
    @TokenIgnore
    public Object syncJuguangRange(@RequestBody cn.hutool.json.JSONObject params) {

        // ⭐ Hutool 的 getStr()
        String startStr = params.getStr("startDate");
        String endStr = params.getStr("endDate");

        LocalDate start = LocalDate.parse(startStr);
        LocalDate end = LocalDate.parse(endStr);

        int count = service.syncJuguangByRange(start, end);

        cn.hutool.json.JSONObject resp = new cn.hutool.json.JSONObject();
        resp.set("message", "聚光平台区间补拉完成");
        resp.set("count", count);

        return resp;
    }



    /**
     * 乘风平台 · 单子账户补漏
     * {
     *   "virtualSellerId": "xxx"
     * }
     */
    @PostMapping("/chengfeng/fixMissingByAccount")
    @TokenIgnore
    public Object fixChengfengByAccount(@RequestBody cn.hutool.json.JSONObject params) {

        String virtualSellerId = params.getStr("virtualSellerId");

        int count = service.fixMissingChengfengBySubAccount(virtualSellerId);

        cn.hutool.json.JSONObject resp = new cn.hutool.json.JSONObject();
        resp.set("message", "乘风平台单账户补漏完成");
        resp.set("count", count);

        return resp;
    }


    /**
     * 聚光平台 · 单广告主补漏
     * {
     *   "advertiserId": 123456
     * }
     */
    @PostMapping("/juguang/fixMissingByAdvertiser")
    @TokenIgnore
    public Object fixJuguangByAdvertiser(@RequestBody cn.hutool.json.JSONObject params) {

        Long advertiserId = params.getLong("advertiserId");

        int count = service.fixMissingJuguangByAdvertiser(advertiserId);

        cn.hutool.json.JSONObject resp = new cn.hutool.json.JSONObject();
        resp.set("message", "聚光平台单广告主补漏完成");
        resp.set("count", count);

        return resp;
    }




}
