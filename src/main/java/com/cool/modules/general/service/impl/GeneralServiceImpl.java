package com.cool.modules.general.service.impl;

import cn.hutool.crypto.digest.MD5;
import cn.hutool.extra.pinyin.PinyinUtil;
import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.feishu.FeiShuEnum;
import com.cool.core.util.PinyinUtils;
import com.cool.modules.base.entity.sys.BaseSysDepartmentEntity;
import com.cool.modules.base.entity.sys.BaseSysRoleEntity;
import com.cool.modules.base.entity.sys.BaseSysUserEntity;
import com.cool.modules.base.entity.sys.BaseSysUserRoleEntity;
import com.cool.modules.base.service.sys.BaseSysDepartmentService;
import com.cool.modules.base.service.sys.BaseSysRoleService;
import com.cool.modules.base.service.sys.BaseSysUserService;
import com.cool.modules.base.service.sys.impl.BaseSysUserServiceImpl;
import com.cool.modules.general.entity.GeneralEntity;
import com.cool.modules.general.mapper.GeneralMapper;
import com.cool.modules.general.service.GeneralService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonParser;
import com.lark.oapi.Client;
import com.lark.oapi.core.utils.Jsons;
import com.lark.oapi.service.contact.v3.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 通用模块
 */
@Service
public class GeneralServiceImpl extends BaseServiceImpl<GeneralMapper, GeneralEntity> implements GeneralService {

    private BaseSysDepartmentService baseSysDepartmentService;
    private BaseSysRoleService baseSysRoleService;
    private BaseSysUserServiceImpl baseSysUserServiceImpl;

    private static final Logger log = LoggerFactory.getLogger(GeneralServiceImpl.class);

    public GeneralServiceImpl(BaseSysDepartmentService baseSysDepartmentService,BaseSysRoleService baseSysRoleService,BaseSysUserServiceImpl baseSysUserServiceImpl) {
        this.baseSysDepartmentService  = baseSysDepartmentService;
        this.baseSysRoleService  = baseSysRoleService;
        this.baseSysUserServiceImpl  = baseSysUserServiceImpl;
    }

    /**
     * 飞书更新部门信息
     * @return
     */
    @Transactional
    public void updateDepartmentFeiShu() throws Exception {
        // 构建client
        Client client = FeiShuEnum.CLIENT;

        // 创建请求对象
        ChildrenDepartmentReq req = ChildrenDepartmentReq.newBuilder()
                .departmentId("0")
                .userIdType("open_id")
                .departmentIdType("open_department_id")
                .fetchChild(true)
                .pageSize(50)
                .build();

        // 发起请求
        ChildrenDepartmentResp resp = client.contact().v3().department().children(req);

        // 处理服务端错误
        if(!resp.success()) {
            System.out.println(String.format("code:%s,msg:%s,reqId:%s, resp:%s",
                    resp.getCode(), resp.getMsg(), resp.getRequestId(), Jsons.createGSON(true, false).toJson(JsonParser.parseString(new String(resp.getRawResponse().getBody(), StandardCharsets.UTF_8)))));
            return;
        }

        // 业务数据处理
        List<Department> records = List.of(resp.getData().getItems());

        // 获取已有部门列表
        List<BaseSysDepartmentEntity> departmentList = baseSysDepartmentService.list();
        Set<String> ids = departmentList.stream()
                .map(BaseSysDepartmentEntity::getDepartmentId)
                .collect(Collectors.toSet());

        // 新增/更新 列表
        List<BaseSysDepartmentEntity> addList = new ArrayList<>();
        List<BaseSysDepartmentEntity> updateList = new ArrayList<>();
        for (Department record : records) {
            BaseSysDepartmentEntity department = new BaseSysDepartmentEntity();
            department.setDepartmentId(record.getOpenDepartmentId()); // 部门ID
            department.setName(record.getName()); // 部门名称
            if (!ids.contains(record.getOpenDepartmentId())) {
                addList.add(department);
            }
        }

        if (addList.size() > 0 ){
            baseSysDepartmentService.saveBatch(addList);
        }
        for (Department record : records) {
            BaseSysDepartmentEntity department = new BaseSysDepartmentEntity();
            if (ids.contains(record.getOpenDepartmentId())){
                department.setId(
                        departmentList.stream()
                                .filter(d -> d.getDepartmentId() != null && d.getDepartmentId().equals(record.getOpenDepartmentId()))
                                .findFirst()
                                .map(BaseSysDepartmentEntity::getId)
                                .orElse(null) // 或抛异常 new IllegalStateException("部门不存在")
                );
                department.setParentId(
                        departmentList.stream()
                                .filter(d -> d.getDepartmentId() != null && d.getDepartmentId().equals(record.getParentDepartmentId()))
                                .findFirst()
                                .map(BaseSysDepartmentEntity::getId)
                                .orElse(null) // 或抛异常 new IllegalStateException("部门不存在")
                );
                updateList.add(department);
            }
            if (updateList.size() > 0 ){
                baseSysDepartmentService.updateBatch(updateList);
            }
        }
    }

    /**
     * 飞书更新用户信息
     * @return
     */
    @Transactional
    public void updatePersonFeiShu() throws Exception {
        // 构建client
        Client client = FeiShuEnum.CLIENT;

        // 获取部门信息
        List<BaseSysDepartmentEntity> departmentList = baseSysDepartmentService.list();
        // 获取角色信息
        List<BaseSysRoleEntity> roleList = baseSysRoleService.list();
        // 获取用户列表
        List<BaseSysUserEntity> userOldList = baseSysUserServiceImpl.list();
        Set<String> ids = userOldList.stream()
                .map(BaseSysUserEntity::getFeiShuId)
                .collect(Collectors.toSet());

        for (BaseSysDepartmentEntity department : departmentList) {
            // 获取部门下人员
            FindByDepartmentUserReq req = FindByDepartmentUserReq.newBuilder()
                    .userIdType("open_id")
                    .departmentIdType("open_department_id")
                    .departmentId(department.getDepartmentId())
                    .pageSize(50)
                    .build();
            // 发起请求
            FindByDepartmentUserResp resp = client.contact().v3().user().findByDepartment(req);
            // 处理服务端错误
            if(!resp.success()) {
                System.out.println(String.format("code:%s,msg:%s,reqId:%s, resp:%s",
                        resp.getCode(), resp.getMsg(), resp.getRequestId(), Jsons.createGSON(true, false).toJson(JsonParser.parseString(new String(resp.getRawResponse().getBody(), StandardCharsets.UTF_8)))));
                return;
            }
            // 业务数据处理
            if (resp.getData().getItems() == null){
                continue;
            }
            List<User> personList = Arrays.asList(resp.getData().getItems());
            for (User user : personList) {

                // 1. 查找是否已经存在该老用户
                BaseSysUserEntity oldUser = userOldList.stream()
                        .filter(u -> u.getFeiShuId() != null && u.getFeiShuId().equals(user.getOpenId()))
                        .findFirst()
                        .orElse(null);

                // 获取部门ID
                Long departmentId = department.getId();

                // 2. 尝试从飞书的职务匹配系统角色ID
                Long matchRoleId = roleList.stream()
                        .filter(role -> user.getJobTitle() != null && user.getJobTitle().equals(role.getName()))
                        .findFirst()
                        .map(BaseSysRoleEntity::getId)
                        .orElse(null);

                BaseSysUserEntity userEntity = new BaseSysUserEntity();

                userEntity.setDepartmentId(departmentId); // 部门id
                userEntity.setEmail(user.getEmail()); // 邮箱
                userEntity.setName(user.getName()); // 名字
                userEntity.setNickName(user.getNickname()); // 昵称
                userEntity.setPhone(user.getMobile()); // 电话
                userEntity.setUsername(PinyinUtils.toPinyinUsername(user.getName())); // 用户名
                userEntity.setStatus(1);                  // 用户状态
                userEntity.setHeadImg(user.getAvatar().getAvatarOrigin()); // 头像
                userEntity.setFeiShuId(user.getOpenId()); // 飞书标识（open_id）
                userEntity.setFeiShuUserId(user.getUserId()); // 飞书 user_id

                // 3. 核心角色分配逻辑：精准控制更新策略
                if (matchRoleId != null) {
                    // 飞书有明确职务且系统中有对应角色，直接覆盖
                    userEntity.setRoleIdList(List.of(matchRoleId));
                } else if (oldUser == null) {
                    // 全新用户且没有对应职务，给个空集合防止底层插入时报错
                    userEntity.setRoleIdList(new ArrayList<>());
                }
                // 注意：如果 matchRoleId 是 null 且是老用户，这里不去 setRoleIdList
                // 这样在转换为 JSONObject 更新时，不会带上 roleIdList 字段，从而完美保留原有角色

                // 更新列表
                if (ids.contains(user.getOpenId())) {
                    userEntity.setId(
                            userOldList.stream()
                                    .filter(d -> d.getFeiShuId() != null && d.getFeiShuId().equals(user.getOpenId()))
                                    .findFirst()
                                    .map(BaseSysUserEntity::getId)
                                    .orElse(null) // 或抛异常 new IllegalStateException("部门不存在")
                    );
                    ObjectMapper mapper = new ObjectMapper();
                    JSONObject jsonObject = mapper.convertValue(userEntity,  JSONObject.class);
                    baseSysUserServiceImpl.update(jsonObject,userEntity);
                } else { // 新增列表
                    ObjectMapper mapper = new ObjectMapper();
                    userEntity.setPassword("123456"); // 密码
                    userEntity.setPasswordV(1); // 密码
                    JSONObject jsonObject = mapper.convertValue(userEntity,  JSONObject.class);
                    baseSysUserServiceImpl.add(jsonObject,userEntity);
                }
            }
        }
    }

    /**
     * 飞书更新职务信息
     * @return
     */
    @Transactional
    public void updateJobFeiShu() throws Exception {
        // 构建client
        Client client = FeiShuEnum.CLIENT;

        int pageSize = 50; // 最大允许的页面大小
        String pageToken = "";  // 初始页码
        List<JobTitle> recordsList = new ArrayList<>();
        do {
            // 创建请求对象
            ListJobTitleReq req = ListJobTitleReq.newBuilder()
                    .pageSize(50)
                    .pageToken(pageToken)
                    .build();

            // 发起请求
            ListJobTitleResp resp = client.contact().v3().jobTitle().list(req);

            // 处理服务端错误
            if(!resp.success()) {
                System.out.println(String.format("code:%s,msg:%s,reqId:%s, resp:%s",
                        resp.getCode(), resp.getMsg(), resp.getRequestId(), Jsons.createGSON(true, false).toJson(JsonParser.parseString(new String(resp.getRawResponse().getBody(), StandardCharsets.UTF_8)))));
                return;
            }
            // 业务数据处理
            List<JobTitle> records = List.of(resp.getData().getItems());
            pageToken = resp.getData().getPageToken();

            recordsList.addAll(records);
            if (records.size()  < pageSize) {
                break; // 最后一页，退出循环
            }
        }while (true);

        recordsList = recordsList.stream().filter(res->res.getStatus()).collect(Collectors.toList());

        // 获取老数据
        List<BaseSysRoleEntity> roleList = baseSysRoleService.list();
        Set<String> ids = roleList.stream()
                .map(BaseSysRoleEntity::getFeiShuId)
                .collect(Collectors.toSet());

        // 新增/更新 列表
        List<BaseSysRoleEntity> addList = new ArrayList<>();
        List<BaseSysRoleEntity> updateList = new ArrayList<>();
        for (JobTitle record : recordsList) {
            BaseSysRoleEntity role = new BaseSysRoleEntity();
            role.setFeiShuId(record.getJobTitleId());
            role.setName(record.getName());
            role.setLabel(record.getName());
            role.setRelevance(1);
            if (ids.contains(record.getJobTitleId())){
                role.setId(
                        roleList.stream()
                                .filter(d -> d.getFeiShuId() != null && d.getFeiShuId().equals(record.getJobTitleId()))
                                .findFirst()
                                .map(BaseSysRoleEntity::getId)
                                .orElse(null) // 或抛异常 new IllegalStateException("部门不存在")
                );
                updateList.add(role);
            }else {
                role.setUserId(1L);
                addList.add(role);
            }
        }
        if (addList.size() > 0 ){
            baseSysRoleService.saveBatch(addList);
        }
        if (updateList.size() > 0 ){
            baseSysRoleService.updateBatch(updateList);
        }

    }
}