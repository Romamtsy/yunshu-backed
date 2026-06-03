package com.cool.modules.xhs.controller.admin;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import com.cool.modules.xhs.entity.PoliceEntity;
import com.cool.modules.xhs.entity.util.XhsAdvancePayment;
import com.cool.modules.xhs.entity.util.XhsRebate;
import com.cool.modules.xhs.service.PoliceService;
import com.mybatisflex.core.query.QueryWrapper;
import com.mybatisflex.core.row.Db;
import com.mybatisflex.core.row.Row;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.cool.core.annotation.TokenIgnore;

import jakarta.annotation.Resource;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/*
@RestController
public class XhsPolicyMigrateController {

    @Resource
    private PoliceService policeService;

    @TokenIgnore
    @GetMapping("/admin/xhs/policy/migrate")
    public String migrate() {
        List<Row> rows = Db.selectAll("temp_xhs_csv");
        if (rows == null || rows.isEmpty()) {
            return "No data found in temp_xhs_csv!";
        }

        int updateCount = 0;
        int insertCount = 0;

        for (Row row : rows) {
            if (row == null) {
                continue;
            }
            String subAccountId = row.getString("ID");
            if (StrUtil.isBlank(subAccountId)) {
                continue;
            }

            PoliceEntity policy = policeService.getOne(QueryWrapper.create().eq(PoliceEntity::getSubAccountId, subAccountId));
            boolean isNew = false;
            
            if (policy == null) {
                policy = new PoliceEntity();
                policy.setSubAccountId(subAccountId);
                policy.setSubAccountName(row.getString("子账户名称"));
                policy.setCustomerShortName(row.getString("客户简称"));
                policy.setPayCompany(row.getString("打款方列表"));
                
                String openDateStr = row.getString("开户时间");
                if (StrUtil.isNotBlank(openDateStr)) {
                    try {
                        policy.setOpenDate(DateUtil.parse(openDateStr).toLocalDateTime());
                    } catch (Exception e) {
                        System.err.println("Failed to parse openDate: " + openDateStr);
                    }
                }
                
                policy.setCustomer(row.getString("客户主体"));
                policy.setCustomerType(row.getString("客户类型"));
                
                policy.setMonthRebate(new ArrayList<>());
                policy.setBiMonthRebate(new ArrayList<>());
                policy.setAdvancePayment(new ArrayList<>());
                isNew = true;
            }
            
            // Ensure lists are initialized
            if (policy.getMonthRebate() == null) policy.setMonthRebate(new ArrayList<>());
            if (policy.getBiMonthRebate() == null) policy.setBiMonthRebate(new ArrayList<>());
            if (policy.getAdvancePayment() == null) policy.setAdvancePayment(new ArrayList<>());
            
            String publicOrPrivate = row.getString("充值方式");
            
            // Process Month Rebate
            processRebate(policy.getMonthRebate(), row.getString("2026年1月"), publicOrPrivate, "2026-01-01", "2026-01-31");
            processRebate(policy.getMonthRebate(), row.getString("2026年2月"), publicOrPrivate, "2026-02-01", "2026-02-28");
            processRebate(policy.getMonthRebate(), row.getString("2026年3月"), publicOrPrivate, "2026-03-01", "2026-03-31");
            processRebate(policy.getMonthRebate(), row.getString("2026年4月"), publicOrPrivate, "2026-04-01", "2026-04-30");
            processRebate(policy.getMonthRebate(), row.getString("2026年5月"), publicOrPrivate, "2026-05-01", "2026-05-31");
            processRebate(policy.getMonthRebate(), row.getString("2026年6月"), publicOrPrivate, "2026-06-01", "2026-06-30");

            // Process Bi-Month Rebate
            processRebate(policy.getBiMonthRebate(), row.getString("2026年1.2双月反"), publicOrPrivate, "2026-01-01", "2026-02-28");
            processRebate(policy.getBiMonthRebate(), row.getString("2026年3.4双月反"), publicOrPrivate, "2026-03-01", "2026-04-30");
            processRebate(policy.getBiMonthRebate(), row.getString("2026年5.6双月反"), publicOrPrivate, "2026-05-01", "2026-06-30");

            // Process Advance Payment
            String advanceType = row.getString("预付/垫款");
            if (StrUtil.isNotBlank(advanceType)) {
                processAdvance(policy.getAdvancePayment(), advanceType, "2026-01-01", "2026-01-31");
                processAdvance(policy.getAdvancePayment(), advanceType, "2026-02-01", "2026-02-28");
                processAdvance(policy.getAdvancePayment(), advanceType, "2026-03-01", "2026-03-31");
                processAdvance(policy.getAdvancePayment(), advanceType, "2026-04-01", "2026-04-30");
                processAdvance(policy.getAdvancePayment(), advanceType, "2026-05-01", "2026-05-31");
                processAdvance(policy.getAdvancePayment(), advanceType, "2026-06-01", "2026-06-30");
            }

            policeService.saveOrUpdate(policy);
            if (isNew) {
                insertCount++;
            } else {
                updateCount++;
            }
        }

        return String.format("Migration completed! Inserted: %d, Updated: %d", insertCount, updateCount);
    }

    private void processRebate(List<XhsRebate> list, String value, String publicOrPrivate, String defaultStartStr, String defaultEndStr) {
        if (StrUtil.isBlank(value)) return;
        
        LocalDate defaultStart = LocalDate.parse(defaultStartStr);
        LocalDate defaultEnd = LocalDate.parse(defaultEndStr);

        // Clean up existing entries within this default date range
        list.removeIf(r -> {
            if (r.getStartDate() == null || r.getEndDate() == null) return false;
            return !r.getStartDate().isBefore(defaultStart) && !r.getEndDate().isAfter(defaultEnd);
        });

        // Parse value
        if (value.contains("=")) {
            // Complex format e.g. "1.1-1.10=8%，1.11-2.28=5%"
            String[] parts = value.split("[,，]");
            for (String part : parts) {
                if (StrUtil.isBlank(part)) continue;
                String[] eqSplit = part.split("=");
                if (eqSplit.length == 2) {
                    String dateRange = eqSplit[0].trim();
                    String rateStr = eqSplit[1].trim();
                    Double rate = parseRate(rateStr);
                    
                    String[] dates = dateRange.split("-");
                    if (dates.length == 2) {
                        try {
                            LocalDate start = parseMonthDay(dates[0].trim(), defaultStart.getYear());
                            LocalDate end = parseMonthDay(dates[1].trim(), defaultStart.getYear());
                            
                            XhsRebate rebate = new XhsRebate();
                            rebate.setStartDate(start);
                            rebate.setEndDate(end);
                            rebate.setPublicOrPrivate(publicOrPrivate);
                            rebate.setRebateNum(rate);
                            list.add(rebate);
                        } catch(Exception e) {
                            System.err.println("Failed to parse date range: " + dateRange + " in value: " + value);
                        }
                    }
                }
            }
        } else {
            // Simple format e.g. "18%", "0%"
            Double rate = parseRate(value);
            XhsRebate rebate = new XhsRebate();
            rebate.setStartDate(defaultStart);
            rebate.setEndDate(defaultEnd);
            rebate.setPublicOrPrivate(publicOrPrivate);
            rebate.setRebateNum(rate);
            list.add(rebate);
        }
    }

    private void processAdvance(List<XhsAdvancePayment> list, String value, String defaultStartStr, String defaultEndStr) {
        if (StrUtil.isBlank(value)) return;
        
        LocalDate defaultStart = LocalDate.parse(defaultStartStr);
        LocalDate defaultEnd = LocalDate.parse(defaultEndStr);

        // Clean up existing entries
        list.removeIf(r -> {
            if (r.getStartDate() == null || r.getEndDate() == null) return false;
            return !r.getStartDate().isBefore(defaultStart) && !r.getEndDate().isAfter(defaultEnd);
        });

        XhsAdvancePayment ap = new XhsAdvancePayment();
        ap.setStartDate(defaultStart);
        ap.setEndDate(defaultEnd);
        ap.setAdvancePayment(value);
        list.add(ap);
    }

    private Double parseRate(String rateStr) {
        if (StrUtil.isBlank(rateStr)) return 0.0;
        rateStr = rateStr.replace("%", "").trim();
        try {
            double val = Double.parseDouble(rateStr);
            if (val >= 1.0) {
                return val / 100.0;
            }
            return val;
        } catch(Exception e) {
            System.err.println("Failed to parse rate: " + rateStr);
            return 0.0;
        }
    }

    private LocalDate parseMonthDay(String md, int year) {
        String[] parts = md.replace(".", "-").split("-");
        int month = Integer.parseInt(parts[0]);
        int day = Integer.parseInt(parts[1]);
        return LocalDate.of(year, month, day);
    }
}
*/
