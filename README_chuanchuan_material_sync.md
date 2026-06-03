# 千川优质/首发素材指标同步任务交接说明

## 1. 任务目标

本任务要实现千川素材激励指标的自动同步入库，目标数据包括：

- 千川优质素材指标
- 千川首发素材指标

最终希望把巨量/方舟后台披露的素材指标数据自动写入本地 MySQL `yunshu` 库中的两张表：

- `tiktok_chuanchuan_high_quality_material`
- `tiktok_chuanchuan_first_publish_material`

要求：

- 全量覆盖更新，不重复入库
- 不修改两张 Entity 结构
- ID 字段保持 `String`
- 金额/业绩字段保持 `Double`
- 优先使用官方 API 或稳定下载链路

## 2. 当前涉及文件

主要改动集中在：

- `src/main/java/com/cool/modules/tiktok/service/impl/ChuanChuanHighQualityMaterialServiceImpl.java`
- `src/main/java/com/cool/modules/tiktok/service/impl/ChuanChuanFirstPublishMaterialServiceImpl.java`
- `src/main/java/com/cool/modules/tiktok/controller/admin/AdminChuanChuanHighQualityMaterialController.java`
- `src/main/java/com/cool/modules/tiktok/controller/admin/AdminChuanChuanFirstPublishMaterialController.java`
- `src/main/resources/cool/data/db/base.json`

两个 Controller 暴露的手动触发接口：

```text
POST /admin/tiktok/chuanChuanHighQualityMaterial/triggerSync
POST /admin/tiktok/chuanChuanFirstPublishMaterial/triggerSync
```

本地测试完整 URL：

```text
POST http://127.0.0.1:8001/admin/tiktok/chuanChuanHighQualityMaterial/triggerSync
POST http://127.0.0.1:8001/admin/tiktok/chuanChuanFirstPublishMaterial/triggerSync
```

## 3. 已完成的阶段

### 3.1 本地 Excel 全量导入已跑通

最早通过本地 Excel 文件直接导入，已验证两张表都能落库：

```text
tiktok_chuanchuan_high_quality_material = 41584
tiktok_chuanchuan_first_publish_material = 41584
```

这个阶段证明：

- Entity 与表结构可以承接 Excel 数据
- Hutool `ExcelUtil` 表头映射可用
- `remove + saveBatch(list, 1000)` 全量覆盖策略可用

### 3.2 Marketing API 素材标签接口被放弃

曾尝试使用：

```text
/open_api/2/file/material_attributes/list/
```

通过 labels 筛选：

```text
FIRST_PUBLISH_MATERIAL
ECP_HIGH_QUALITY_MATERIAL
```

结论：该接口只能返回素材标签/基础信息，无法覆盖原始披露 Excel 里的对账字段，例如：

- 客户集团
- 代理公司
- 代理商集团
- 非收优质素材竞价业绩
- 非收首发素材竞价业绩

因此不适合作为最终数据源。

### 3.3 方舟网页 Cookie + metric_show 接口被验证但未最终采用

曾尝试通过 Playwright 登录方舟后台，然后调用：

```text
https://agent.oceanengine.com/apps/rebate/backend/rebate-agent/incentive-insight/download/metric_show
```

结果：

```json
{"code":0,"msg":"success","data":null}
```

该接口更像触发/展示接口，不直接返回 Excel 文件流或下载 URL。继续走网页自动点击时，又遇到页面按钮定位不稳定问题。

因此该路线目前不是首选。

### 3.4 官方开放平台异步下载接口已切换到 common_download

最初使用旧接口：

```text
/open_api/2/file/rebate/material_download/create_task/
/open_api/2/file/rebate/material_download/get_download_task_list/
/open_api/2/file/rebate/material_download/download_file/
```

巨量返回：

```json
{
  "code": 40000,
  "message": "当前接口仅可查询2024年数据，25年数据由新接口承接。接口文档参考：https://open.oceanengine.com/labels/7/docs/1819289415886986?origin=left_nav"
}
```

于是已按新思路切换为 2025/2026 年通用下载接口：

```text
/open_api/2/file/rebate/common_download/create_task/
/open_api/2/file/rebate/common_download/get_download_task_list/
/open_api/2/file/rebate/common_download/download_file/
```

当前两个 Service 的 `syncData()` 都已切到官方 API 模式：

```text
create_task -> get_download_task_list -> download_file -> ExcelUtil 解析 -> 清表 saveBatch
```

## 4. 当前代码逻辑

### 4.1 Token 来源

代码优先读取 JVM 参数或环境变量：

```text
-Dchuanchuan.rebate.access-token=xxx
CHUANCHUAN_REBATE_ACCESS_TOKEN
```

如果没有传，则从数据库 `token` 表读取：

```text
token_type = qianchuan
```

再兜底读取：

```text
token_type = ad
```

### 4.2 agent_id 来源

代码优先读取：

```text
-Dchuanchuan.rebate.agent-id=xxx
CHUANCHUAN_REBATE_AGENT_ID
```

默认值暂时是项目里已有的千川代理商 ID：

```text
1696270386395213
```

### 4.3 period/year/month 来源

代码优先读取：

```text
-Dchuanchuan.rebate.period=2026-05
CHUANCHUAN_REBATE_PERIOD
```

然后拆成新接口需要的字段：

```json
{
  "year": 2026,
  "quarter": 2,
  "month": "5"
}
```

当前创建任务请求体形态：

```json
{
  "agent_id": 1696270386395213,
  "year": 2026,
  "quarter": 2,
  "month": "5"
}
```

## 5. 当前待验证点

最重要的待验证点：

**`common_download` 三个接口路径和响应结构是否完全正确。**

当前假设路径是：

```text
POST /open_api/2/file/rebate/common_download/create_task/
GET  /open_api/2/file/rebate/common_download/get_download_task_list/
GET  /open_api/2/file/rebate/common_download/download_file/
```

如果触发后返回 404、接口不存在、参数错误，下一步需要按新文档核对：

- 创建任务接口真实 URL
- 查询任务接口真实 URL
- 下载文件接口真实 URL
- `query_id` 字段名
- `query_status` 字段名与枚举
- `task_id` 字段名
- 下载接口返回的是文件流还是 JSON 下载地址

用户当前提供的新文档线索：

```text
https://open.oceanengine.com/labels/7/docs/1819289415886986?origin=left_nav
```

## 6. 怎样继续测试

启动后端：

```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=local -Dchuanchuan.rebate.period=2026-05
```

如果不确定数据库 `token` 表是否有可用 token，可以显式传：

```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=local -Dchuanchuan.rebate.access-token=你的AccessToken -Dchuanchuan.rebate.agent-id=1696270386395213 -Dchuanchuan.rebate.period=2026-05
```

然后调用：

```text
POST http://127.0.0.1:8001/admin/tiktok/chuanChuanHighQualityMaterial/triggerSync
```

观察日志：

```text
[ChuanChuanMaterialSync][优质素材] official api sync start
[ChuanChuanMaterialSync][优质素材] official create common task request body=...
[ChuanChuanMaterialSync][优质素材] official create task ok, queryId=...
[ChuanChuanMaterialSync][优质素材] official poll attempt ...
[ChuanChuanMaterialSync][优质素材] official task succeed, taskId=...
[ChuanChuanMaterialSync][优质素材] official Excel parsed rows=...
[ChuanChuanMaterialSync][优质素材] official database overwrite finished
```

如果失败，请重点保存：

- `official create common task request body=...`
- 巨量返回 JSON
- HTTP 状态码
- request_id

## 7. 数据字段风险

当前数据库表字段来自原始人工下载的“激励洞察指标披露 Excel”，字段包括：

优质素材表核心字段：

- 投放账户ID
- 客户信息（名称）
- 客户信息（ID）
- 代理信息（名称）
- 代理信息（ID）
- 代理商集团名称
- 素材id
- 代理公司信息（名称）
- 代理公司信息（ID）
- 客户集团（名称）
- 客户集团（ID）
- 是否千川优质素材
- 非收优质素材竞价业绩
- 是否优质&星图素材
- 非收优质&星图素材竞价业绩

首发素材表核心字段：

- 投放账户ID
- 客户信息（名称）
- 客户信息（ID）
- 代理信息（名称）
- 代理信息（ID）
- 代理商集团名称
- 素材id
- 代理公司信息（名称）
- 代理公司信息（ID）
- 客户集团（名称）
- 客户集团（ID）
- 是否千川首发素材
- 非收首发素材竞价业绩

风险：

官方 `common_download` 下载出的 Excel 是否包含这些完整字段，目前还没有最终验证。即使 API 任务创建成功，也需要拿到 Excel 后核对表头。

如果官方 Excel 表头和当前数据库字段不一致，需要二选一：

1. 继续寻找后台“指标披露 Excel”的真实下载链路。
2. 根据官方 Excel 新字段重做落库映射，但这可能无法完全覆盖业务所需字段。

## 8. 编译状态

最近一次编译命令：

```powershell
mvn -DskipTests compile test-compile
```

结果：

```text
BUILD SUCCESS
```

## 9. 给接手人的建议

优先级建议：

1. 先跑优质素材接口，验证 `common_download/create_task` 是否成功。
2. 如果 create_task 成功，再看轮询接口是否成功。
3. 如果轮询成功，再看 download_file 返回文件流还是 URL。
4. 拿到 Excel 后，第一件事不是急着入库，而是打印/核对表头。
5. 若表头与本地 Excel 一致，再继续跑首发表。
6. 若表头不一致，停止改代码，先和业务确认官方接口是否能替代指标披露 Excel。

当前最关键的不确定性不是 Java 代码，而是巨量新文档 `common_download` 的真实接口细节与下载 Excel 表头。
