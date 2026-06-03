package com.cool.modules.cy.service.impl;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.coze.CozeService;
import com.cool.modules.cy.entity.CyBaseEntity;
import com.cool.modules.cy.entity.CyMimicEntity;
import com.cool.modules.cy.entity.CySensitiveEntity;
import com.cool.modules.cy.entity.CySplitEntity;
import com.cool.modules.cy.mapper.CyMimicMapper;
import com.cool.modules.cy.service.CyBaseService;
import com.cool.modules.cy.service.CyMimicService;
import com.cool.modules.cy.service.CySensitiveService;
import com.cool.modules.cy.service.CySplitService;
import com.google.gson.JsonObject;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.util.*;

import static java.lang.Math.random;

/**
 * 策源管理-文案基础
 */
@Service
public class CyMimicServiceImpl extends BaseServiceImpl<CyMimicMapper, CyMimicEntity> implements CyMimicService {
}