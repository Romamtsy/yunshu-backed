package com.cool.modules.xhs.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.xiaohongshu.XhsApiUtil;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.x2.service.AdIndustryMatchService;
import com.cool.modules.x2.service.PgyNoteDetailService;
import com.cool.modules.x2.service.SPUDetailService;
import com.cool.modules.x2.service.UnbindNoteDetailService;
import com.cool.modules.x2.service.impl.TargetDetailServiceImpl;
import com.cool.modules.xhs.entity.PoliceEntity;
import com.cool.modules.xhs.entity.util.XhsAdvancePayment;
import com.cool.modules.xhs.entity.util.XhsRebate;
import com.cool.modules.xhs.mapper.PoliceMapper;
import com.cool.modules.xhs.service.PoliceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

import com.alibaba.fastjson2.JSONObject;
import com.mybatisflex.core.query.QueryWrapper;
import com.mybatisflex.core.paginate.Page;

import com.cool.core.base.ModifyEnum;
import com.cool.core.exception.CoolException;
import org.springframework.transaction.annotation.Transactional;

import com.cool.modules.finance.entity.PayGroupEntity;


/**
 * 小红书-政策管理
 */
@Service
public class PoliceServiceImpl extends BaseServiceImpl<PoliceMapper, PoliceEntity> implements PoliceService {

    private static final Logger log = LoggerFactory.getLogger(TargetDetailServiceImpl.class);
    private TokenService tokenService;

    public PoliceServiceImpl(TokenService tokenService) {
        this.tokenService  = tokenService;
    }

    // ✅【新增】默认充值方式
    private static final String DEFAULT_PAY_TYPE = "对公";

    /* ========================
     * 1. 分页
     * ======================== */
    @Override
    public Page<PoliceEntity> page(JSONObject params, Page<PoliceEntity> page) {

        QueryWrapper qw = QueryWrapper.create();

        qw.like(PoliceEntity::getSubAccountName, params.getString("subAccountName"));
        qw.like(PoliceEntity::getCustomerShortName, params.getString("customerShortName"));

        if (params.getString("subAccountId") != null) {
            qw.eq(PoliceEntity::getSubAccountId, params.getString("subAccountId"));
        }

        qw.like(PoliceEntity::getCustomerType, params.getString("customerType"));
        qw.orderBy(PoliceEntity::getCreateTime, false);

        return mapper.paginate(page, qw);
    }


    /* ========================
     * 2. Excel 导入
     * ======================== */
    @Override
    public void initPolicyFromExcel(List<JSONObject> excelList) {

        List<PoliceEntity> saveList = new ArrayList<>();

        int index = 0;
        for (JSONObject row : excelList) {
            index++;
            try {
                System.out.println("【INIT】开始解析第 " + index + " 行");
                saveList.add(parseExcelRow(row));
            } catch (Exception e) {
                System.out.println("【INIT】解析第 " + index + " 行异常: " + e.getMessage());
            }
        }

        this.saveBatch(saveList);
    }



    /* ========================
     * 3. 单行解析
     * ======================== */
    private PoliceEntity parseExcelRow(JSONObject row) {

        System.out.println("【ROW】原始数据: " + row.toJSONString());

        PoliceEntity entity = new PoliceEntity();

        entity.setSubAccountId(row.getString("ID"));
        entity.setSubAccountName(row.getString("子账户名称"));
        entity.setCustomerShortName(row.getString("客户简称"));
        entity.setPayCompany(row.getString("打款方列表"));
        entity.setCustomer(row.getString("客户主体"));
        entity.setCustomerType(row.getString("客户类型"));
        entity.setRemark(row.getString("备注"));

        /* ========== 开户时间 ========== */
        Object rawOpen = row.get("开户时间");

        LocalDateTime parsedOpenDate = parseOpenDate(rawOpen);
        entity.setOpenDate(parsedOpenDate);
        System.out.println("【OPEN_DATE】解析结果: " + parsedOpenDate);

        /* ========== 默认返点 ========== */
        entity.setDefaultRebate(toRebateNumber(row.getString("默认返点")));

        /* ========= 单月 & 双月（多年份支持） ========= */
        entity.setMonthRebate(parseMonthRebate(row));
        entity.setBiMonthRebate(parseBiMonthRebate(row));
        entity.setAdvancePayment(parseAdvancePayment(row));

        return entity;
    }


    /* ========================
     * 开户时间解析（最终版）
     * ======================== */
    private LocalDateTime parseOpenDate(Object raw) {

        if (raw == null) return null;

        try {
            // Excel 数值型（时间戳）
            if (raw instanceof Number) {
                long ts = ((Number) raw).longValue();
                return LocalDateTime.ofInstant(
                        java.time.Instant.ofEpochMilli(ts),
                        java.time.ZoneId.systemDefault()
                );
            }

            // 字符串格式
            String s = raw.toString().trim();
            if (s.isEmpty()) return null;

            s = s.replace("/", "-");

            if (!s.contains(" ")) {
                return LocalDate.parse(s).atStartOfDay();
            }

            DateTimeFormatter f = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return LocalDateTime.parse(s, f);

        } catch (Exception e) {
            System.out.println("【OPEN_DATE】解析失败: " + raw + " | 错误: " + e.getMessage());
            return null;
        }
    }


    /* ========================
     * 4. 单月政策解析（自动识别：xxxx年xx月）
     * ======================== */
    private List<XhsRebate> parseMonthRebate(JSONObject row) {

        String publicOrPrivate = row.getString("充值方式");

        List<XhsRebate> list = new ArrayList<>();

        for (String key : row.keySet()) {

            if (!key.contains("年") || !key.contains("月") || key.contains("双月反")) {
                continue;
            }

            String val = row.getString(key);
            if (val == null || val.isBlank()) continue;

            try {
                int year = Integer.parseInt(key.substring(0, key.indexOf("年")));
                int month = Integer.parseInt(
                        key.substring(key.indexOf("年") + 1, key.indexOf("月"))
                );

                list.addAll(parseRebateString(val, year, month, publicOrPrivate));

            } catch (Exception e) {
                System.out.println("【MONTH_PARSE】错误 key=" + key + " err=" + e.getMessage());
            }
        }

        list.sort(Comparator.comparing(XhsRebate::getStartDate));
        return list;
    }



    /* ========================
     * 5. 双月政策解析（自动识别多年份）
     * ======================== */
    private List<XhsRebate> parseBiMonthRebate(JSONObject row) {

        String publicOrPrivate = row.getString("充值方式");

        List<XhsRebate> list = new ArrayList<>();

        for (String key : row.keySet()) {

            if (!key.contains("双月反") || !key.contains(".")) continue;

            String val = row.getString(key);
            if (val == null || val.isBlank()) continue;

            try {
                int year = Integer.parseInt(key.substring(0, key.indexOf("年")));

                String mid = key.substring(key.indexOf("年") + 1, key.indexOf("双月反"));
                String[] mm = mid.split("\\.");

                int m1 = Integer.parseInt(mm[0]);
                int m2 = Integer.parseInt(mm[1]);

                list.addAll(parseBiMonthRebateValue(val, year, m1, m2,publicOrPrivate));

            } catch (Exception e) {
                System.out.println("【BIMONTH_PARSE】列解析失败: key=" + key + " | err=" + e.getMessage());
            }
        }

        list.sort(Comparator.comparing(XhsRebate::getStartDate));
        return list;
    }

    /**
     * ========================
     * 6. 垫付款解析（逻辑同单月，但无返点率）
     * ========================
     * Excel 列示例：
     * 2025年9月垫付款  → 垫付 / 预付
     */
    private List<XhsAdvancePayment> parseAdvancePayment(JSONObject row) {

        // 1️⃣ 读取垫付款类型（预付 / 垫付）
        String advancePayment = row.getString("预付/垫款");
        if (advancePayment == null || advancePayment.isBlank()) {
            return new ArrayList<>();
        }

        List<XhsAdvancePayment> list = new ArrayList<>();

        // 2️⃣ 时间范围：今年 1 月 1 日 → 今天
        LocalDate today = LocalDate.now();
        LocalDate startDate = LocalDate.of(today.getYear(), 1, 1);

        YearMonth current = YearMonth.from(startDate);
        YearMonth endYm = YearMonth.from(today);

        // 3️⃣ 按月生成
        while (!current.isAfter(endYm)) {

            LocalDate monthStart = current.atDay(1);
            LocalDate monthEnd = current.atEndOfMonth();

            // 最后一个月不能超过今天
            if (monthEnd.isAfter(today)) {
                monthEnd = today;
            }

            XhsAdvancePayment ap = new XhsAdvancePayment();
            ap.setStartDate(monthStart);
            ap.setEndDate(monthEnd);
            ap.setAdvancePayment(advancePayment); // 预付 / 垫付（整条数据统一）

            list.add(ap);

            current = current.plusMonths(1);
        }

        return list;
    }



    /* ========================
     * 双月反字段值解析
     * ======================== */
    private List<XhsRebate> parseBiMonthRebateValue(String val,
                                                    int year,
                                                    int m1,
                                                    int m2,
                                                    String publicOrPrivate) {

        List<XhsRebate> list = new ArrayList<>();

        // 若是 “4%” 类简单值 → 整个区间同一返点
        if (!val.contains("=")) {
            Double num = toRebateNumber(val);

            XhsRebate r = new XhsRebate();
            r.setStartDate(LocalDate.of(year, m1, 1));
            r.setEndDate(YearMonth.of(year, m2).atEndOfMonth());
            r.setRebateNum(num);
            r.setPublicOrPrivate(publicOrPrivate);

            list.add(r);
            return list;
        }

        // 若是复杂区间：9.1-9.5=20%,9.6-10.31=15%
        String normalized = val.replace("，", ",");
        String[] parts = normalized.split(",");

        for (String seg : parts) {

            try {
                String[] kv = seg.split("=");
                String[] dates = kv[0].trim().split("-");

                LocalDate start = parseBiMonthDate(dates[0], year, m1);
                LocalDate end = parseBiMonthDate(dates[1], year, m1);

                Double num = toRebateNumber(kv[1].trim());

                XhsRebate r = new XhsRebate();
                r.setStartDate(start);
                r.setEndDate(end);
                r.setRebateNum(num);
                r.setPublicOrPrivate(DEFAULT_PAY_TYPE); // ✅【新增】默认对公

                list.add(r);

            } catch (Exception e) {
                System.out.println("【BIMONTH_VALUE_ERR】解析失败 seg=" + seg + " | err=" + e.getMessage());
            }
        }

        return list;
    }


    /* ========================
     * 双月反内部日期解析（9.1、10.31）
     * ======================== */
    private LocalDate parseBiMonthDate(String raw, int year, int firstMonth) {

        raw = raw.replace("/", ".").trim();

        String[] p = raw.split("\\.");

        int month;
        int day;

        if (p.length == 2) {
            month = Integer.parseInt(p[0]);
            day = Integer.parseInt(p[1]);
        } else {
            month = firstMonth;
            day = Integer.parseInt(p[0]);
        }

        return LocalDate.of(year, month, day);
    }


    /* ========================
     * 区间解析（单月）
     * ======================== */
    private List<XhsRebate> parseRebateString(String str, int year, int defaultMonth,String publicOrPrivate) {

        List<XhsRebate> list = new ArrayList<>();

        if (str.contains("=")) {

            String normalized = str.replace("，", ",");

            for (String seg : normalized.split(",")) {
                XhsRebate r = parseSegment(seg.trim(), year, defaultMonth);
                if (r != null) list.add(r);
            }

        } else {
            list.add(simpleRebate(year, defaultMonth, str,publicOrPrivate));
        }

        return list;
    }


    /* ========================
     * 复杂区间解析（9.1-9.5=15%）
     * ======================== */
    private XhsRebate parseSegment(String seg, int year, int defaultMonth) {

        try {
            String[] kv = seg.split("=");

            String[] dates = kv[0].trim().split("-");
            LocalDate start = parseDate(dates[0], year, defaultMonth);
            LocalDate end = parseDate(dates[1], year, defaultMonth);

            XhsRebate r = new XhsRebate();
            r.setStartDate(start);
            r.setEndDate(end);
            r.setRebateNum(toRebateNumber(kv[1].trim()));
            r.setPublicOrPrivate(DEFAULT_PAY_TYPE); // ✅【新增】默认对公
            return r;

        } catch (Exception e) {
            System.out.println("【SEG_ERR】seg=" + seg + " | err=" + e.getMessage());
            return null;
        }
    }


    /* ========================
     * 单月简单格式，如 "0.2"
     * ======================== */
    private XhsRebate simpleRebate(int year, int month, String val,String publicOrPrivate) {

        Double num = toRebateNumber(val);
        YearMonth ym = YearMonth.of(year, month);

        XhsRebate r = new XhsRebate();
        r.setStartDate(ym.atDay(1));
        r.setEndDate(ym.atEndOfMonth());
        r.setRebateNum(num);
        r.setPublicOrPrivate(publicOrPrivate); // ✅【新增】默认对公

        return r;
    }


    /* ========================
     * 日期解析 9.1 → 年/月/日
     * ======================== */
    private LocalDate parseDate(String raw, int year, int defaultMonth) {

        raw = raw.replace("/", ".");

        String[] p = raw.split("\\.");

        int month = p.length > 1 ? Integer.parseInt(p[0]) : defaultMonth;
        int day = Integer.parseInt(p[p.length - 1]);

        return LocalDate.of(year, month, day);
    }


    /* ========================
     * 百分比转换
     * ======================== */
    private Double toRebateNumber(String s) {

        if (s == null) return null;

        s = s.trim();
        if (s.isEmpty()) return null;

        boolean percent = s.endsWith("%");

        s = s.replace("%", "").trim();
        if (s.isEmpty()) return null;

        double v = Double.parseDouble(s);
        return percent ? v / 100.0 : v;
    }


    @Override
    public void modifyBefore(cn.hutool.json.JSONObject requestParams,
                             PoliceEntity entity,
                             ModifyEnum type) {

        if (entity == null) {
            return;
        }

        String subAccountId = entity.getSubAccountId();
        Long id = entity.getId();

        if (subAccountId == null || subAccountId.trim().isEmpty()) {
            throw new CoolException("子账户 ID 不能为空！", 400);
        }

        if (type == ModifyEnum.ADD) {

            long count = this.count(
                    QueryWrapper.create()
                            .eq(PoliceEntity::getSubAccountId, subAccountId)
            );

            if (count > 0) {
                throw new CoolException("子账户 ID 已存在，禁止新增！", 400);
            }
        }

        if (type == ModifyEnum.UPDATE) {

            long count = this.count(
                    QueryWrapper.create()
                            .eq(PoliceEntity::getSubAccountId, subAccountId)
                            .ne(PoliceEntity::getId, id)
            );

            if (count > 0) {
                throw new CoolException("修改失败：子账户 ID 已存在，不能与其他记录重复！", 400);
            }
        }

        // 防重叠严格校验
        checkTimeOverlap(entity.getAdvancePayment(), entity.getMonthRebate());
    }


    /**
     * 校验垫付款 / 单月返点时间区间是否存在重叠
     */
    private void checkTimeOverlap(List<XhsAdvancePayment> advancePayments,
                                  List<XhsRebate> monthRebates) {
        // 1. 校验垫付款重叠
        if (advancePayments != null && advancePayments.size() > 1) {
            List<XhsAdvancePayment> sorted = new ArrayList<>(advancePayments);
            sorted.sort(Comparator.comparing(XhsAdvancePayment::getStartDate));
            for (int i = 0; i < sorted.size() - 1; i++) {
                if (!sorted.get(i).getEndDate().isBefore(sorted.get(i + 1).getStartDate())) {
                    throw new CoolException("垫付款时间区间存在重叠，请检查！", 400);
                }
            }
        }
        // 2. 校验单月返点重叠
        if (monthRebates != null && monthRebates.size() > 1) {
            List<XhsRebate> sorted = new ArrayList<>(monthRebates);
            sorted.sort(Comparator.comparing(XhsRebate::getStartDate));
            for (int i = 0; i < sorted.size() - 1; i++) {
                if (!sorted.get(i).getEndDate().isBefore(sorted.get(i + 1).getStartDate())) {
                    throw new CoolException("单月返点时间区间存在重叠，请检查！", 400);
                }
            }
        }
    }

    /**
     * ==========================================
     * 自动顺延全部政策（无条件）
     * 所有记录每月、每双月自动延续
     * ==========================================
     */
    @Override
    public void autoExtendPolicy() {

        List<PoliceEntity> list = this.list();
        LocalDate today = LocalDate.now();

        for (PoliceEntity p : list) {

            boolean changed = false;

            /* ======================
             * 1) 单月返点自动顺延
             * ====================== */
            List<XhsRebate> monthList = p.getMonthRebate();
            if (monthList != null && !monthList.isEmpty()) {

                monthList.sort(Comparator.comparing(XhsRebate::getStartDate));
                XhsRebate last = monthList.get(monthList.size() - 1);

                LocalDate nextMonthStart = last.getEndDate().plusDays(1);
                YearMonth ym = YearMonth.from(nextMonthStart);

                if (!nextMonthStart.isAfter(today)) {

                    XhsRebate r = new XhsRebate();
                    r.setStartDate(nextMonthStart);
                    r.setEndDate(ym.atEndOfMonth());
                    r.setRebateNum(last.getRebateNum());

                    // 🔁【继承】继承上个月充值方式，空则对公
                    r.setPublicOrPrivate(
                            last.getPublicOrPrivate() != null && !last.getPublicOrPrivate().isBlank()
                                    ? last.getPublicOrPrivate()
                                    : DEFAULT_PAY_TYPE
                    );

                    monthList.add(r);
                    changed = true;
                }
            }

            /* ======================
             * 2) 双月返点自动顺延
             * ====================== */
            List<XhsRebate> biList = p.getBiMonthRebate();
            if (biList != null && !biList.isEmpty()) {

                biList.sort(Comparator.comparing(XhsRebate::getStartDate));
                XhsRebate last = biList.get(biList.size() - 1);

                LocalDate nextBiStart = last.getEndDate().plusDays(1);
                int nextMonth = nextBiStart.getMonthValue();

                if (nextBiStart.getDayOfMonth() == 1 && (nextMonth % 2 == 1)) {

                    YearMonth ym1 = YearMonth.from(nextBiStart);
                    YearMonth ym2 = ym1.plusMonths(1);

                    if (!nextBiStart.isAfter(today)) {

                        XhsRebate r = new XhsRebate();
                        r.setStartDate(ym1.atDay(1));
                        r.setEndDate(ym2.atEndOfMonth());
                        r.setRebateNum(last.getRebateNum());

                        // 🔁【继承】继承上个双月充值方式，空则对公
                        r.setPublicOrPrivate(
                                last.getPublicOrPrivate() != null && !last.getPublicOrPrivate().isBlank()
                                        ? last.getPublicOrPrivate()
                                        : DEFAULT_PAY_TYPE
                        );

                        biList.add(r);
                        changed = true;
                    }
                }
            }

            /* ======================
             * 3) 垫付款自动顺延（按月）
             * ====================== */
            List<XhsAdvancePayment> apList = p.getAdvancePayment();
            if (apList != null && !apList.isEmpty()) {

                apList.sort(Comparator.comparing(XhsAdvancePayment::getStartDate));
                XhsAdvancePayment last = apList.get(apList.size() - 1);

                LocalDate nextMonthStart = last.getEndDate().plusDays(1);
                YearMonth ym = YearMonth.from(nextMonthStart);

                if (!nextMonthStart.isAfter(today)) {

                    XhsAdvancePayment ap = new XhsAdvancePayment();
                    ap.setStartDate(nextMonthStart);
                    ap.setEndDate(ym.atEndOfMonth());

                    // 🔁 继承上个月垫付类型
                    ap.setAdvancePayment(last.getAdvancePayment());

                    apList.add(ap);
                    changed = true;
                }
            }


            if (changed) {
                this.updateById(p);
            }
        }
    }

    /**
     * ==========================================
     * 自动获取小红书主体开户时间
     * ==========================================
     */
    @Transactional
    @Override
    public void syncOpenDate() {

        // 1. 取 token
        TokenEntity token = tokenService.list(
                QueryWrapper.create()
                        .eq(TokenEntity::getTokenType, "xhs-access-token-partner")
        ).stream().findFirst().orElse(null);

        if (token == null) {
            throw new RuntimeException("❌ 未找到 xhs-access-token-partner");
        }

        String cookie = "access-token-partner.xiaohongshu.com=" + token.getAccessToken();
//        LocalDate end = LocalDate.now().minusDays(1);
        LocalDate end = LocalDate.of(2025, 12, 31);
        LocalDate start = LocalDate.of(2025, 1, 1);
//        LocalDate start = end.minusDays(7);

        String endDate = end.toString();
        String startDate = start.toString();

        int pageNo = 1;
        int pageSize = 100;

        log.info("🚀 小红书主体开户时间同步开始");

        Map<String, LocalDateTime> openDateMap = new HashMap<>();

        while (true) {

            String body;
            try {
                body = XhsApiUtil.getDashboardOpenDate(cookie, pageNo, pageSize, startDate, endDate);
            } catch (Exception e) {
                log.error("❌ 请求失败 pageNo={}", pageNo, e);
                break;
            }

            JSONObject json = JSON.parseObject(body);
            JSONObject detailListVo = json.getJSONObject("data").getJSONObject("detailListVo");

            JSONArray detailVoList = detailListVo.getJSONArray("detailVoList");
            int pageCount = detailListVo.getIntValue("pageCount");

            log.info("➡ 同步开户时间 第 {}/{} 页，{} 条",
                    pageNo, pageCount, detailVoList.size());

            for (Object obj : detailVoList) {
                JSONObject row = (JSONObject) obj;
                JSONArray targetList = row.getJSONArray("targetList");

                if (targetList == null) continue;

                Map<String, String> valueMap = parseTargetList(targetList);

                String brandName = valueMap.get("brand_company_name");
                String createTime = valueMap.get("create_time");

                if (brandName == null || createTime == null) continue;

                LocalDateTime time = LocalDateTime.parse(
                        createTime,
                        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                );

                // 保留最早开户时间
                openDateMap.merge(
                        brandName,
                        time,
                        (oldVal, newVal) -> oldVal.isBefore(newVal) ? oldVal : newVal
                );
            }

            if (pageNo >= pageCount) break;
            pageNo++;
        }

        if (openDateMap.isEmpty()) {
            log.warn("⚠ 未获取到任何开户时间数据");
            return;
        }

        // 3. 批量更新主体开户时间
        batchUpdatePolicyOpenDate(openDateMap);

        log.info("🎉 小红书主体开户时间同步完成，共 {} 个主体", openDateMap.size());
    }

    private Map<String, String> parseTargetList(JSONArray targetList) {
        Map<String, String> map = new HashMap<>();

        for (Object o : targetList) {
            JSONObject t = (JSONObject) o;
            String code = t.getString("targetCode");
            String value = t.getString("targetValue");

            if (value != null) {
                value = value.trim();
            }
            map.put(code, value);
        }
        return map;
    }

    /**
     * 批量更新小红书政策表开户时间
     * 通过 customer 匹配，customer 可能命中多条
     */
    private void batchUpdatePolicyOpenDate(
            Map<String, LocalDateTime> openDateMap
    ) {

        if (openDateMap.isEmpty()) {
            return;
        }

        // 1. 一次性查出所有命中的 policy
        List<PoliceEntity> policyList = this.list(
                QueryWrapper.create()
                        .in(PoliceEntity::getCustomer, openDateMap.keySet())
        );

        if (policyList.isEmpty()) {
            log.warn("⚠ xhs_policy 未命中任何 customer");
            return;
        }

        List<PoliceEntity> updateList = new ArrayList<>();

        for (PoliceEntity policy : policyList) {

            // 只更新 openDate 为空的，防止覆盖人工维护
            if (policy.getOpenDate() != null) {
                continue;
            }

            LocalDateTime openDate = openDateMap.get(policy.getCustomer());
            if (openDate == null) {
                continue;
            }

            policy.setOpenDate(openDate);
            updateList.add(policy);
        }

        if (updateList.isEmpty()) {
            log.info("ℹ️ 所有命中的 policy 均已有开户时间，无需更新");
            return;
        }

        // 2. 批量更新
        this.updateBatch(updateList);

        log.info("✅ xhs_policy 更新开户时间 {} 条", updateList.size());
    }





    @jakarta.annotation.Resource
    private com.cool.modules.finance.mapper.PayGroupMapper payGroupMapper;

    @Override
    public void syncPayCompanyByCustomerShortName() {

        /* ==========================
         * 1️⃣ 查询并聚合 fin_pay_group
         * group_name -> List<pay_company>
         * ========================== */
        List<PayGroupEntity> payGroupList = payGroupMapper
                .selectAll();

        if (payGroupList == null || payGroupList.isEmpty()) {
            return;
        }

        // 聚合结果
        java.util.Map<String, List<String>> groupPayCompanyMap = new java.util.HashMap<>();

        for (PayGroupEntity pg : payGroupList) {
            if (pg.getGroupName() == null || pg.getGroupName().isBlank()) {
                continue;
            }
            if (pg.getPayCompany() == null || pg.getPayCompany().isBlank()) {
                continue;
            }

            groupPayCompanyMap
                    .computeIfAbsent(pg.getGroupName(), k -> new ArrayList<>())
                    .add(pg.getPayCompany());
        }

        if (groupPayCompanyMap.isEmpty()) {
            return;
        }

        /* ==========================
         * 2️⃣ 查询政策表并匹配写回
         * ========================== */
        List<PoliceEntity> policyList = this.list(
                QueryWrapper.create()
                        .isNotNull(PoliceEntity::getCustomerShortName)
        );

        if (policyList == null || policyList.isEmpty()) {
            return;
        }

        for (PoliceEntity policy : policyList) {

            String customerShortName = policy.getCustomerShortName();
            if (customerShortName == null || customerShortName.isBlank()) {
                continue;
            }

            List<String> payCompanyList = groupPayCompanyMap.get(customerShortName);
            if (payCompanyList == null || payCompanyList.isEmpty()) {
                continue;
            }

            // 去重 + 拼接
            String mergedPayCompany = payCompanyList.stream()
                    .distinct()
                    .collect(java.util.stream.Collectors.joining(","));

            // 相同不更新
            if (mergedPayCompany.equals(policy.getPayCompany())) {
                continue;
            }

            PoliceEntity update = new PoliceEntity();
            update.setId(policy.getId());
            update.setPayCompany(mergedPayCompany);

            this.updateById(update);
        }
    }





}
