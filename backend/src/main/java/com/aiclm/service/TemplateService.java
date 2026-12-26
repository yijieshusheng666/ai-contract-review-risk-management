package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.JsonUtils;
import com.aiclm.common.UserContextHolder;
import com.aiclm.dto.TemplateDtos.TemplateSaveRequest;
import com.aiclm.dto.TemplateDtos.TemplateUpdateRequest;
import com.aiclm.dto.TemplateDtos.TemplateVersionRequest;
import com.aiclm.entity.Template;
import com.aiclm.entity.OfficialTemplate;
import com.aiclm.mapper.TemplateMapper;
import com.aiclm.mapper.OfficialTemplateMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 模板库管理：分类、版本、适用范围与启用状态
 * 模板按版本存储，发布新版本不覆盖历史版本，已生成草稿保持原版本不变
 */
@Service
@RequiredArgsConstructor
public class TemplateService {

    private static final Set<String> CATEGORIES = Set.of(
            Consts.TYPE_PURCHASE, Consts.TYPE_SALES, Consts.TYPE_SERVICE,
            Consts.TYPE_LEASE, Consts.TYPE_CONFIDENTIAL, Consts.TYPE_LABOR);

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(.+?)}}");

    private final TemplateMapper templateMapper;
    private final OfficialTemplateMapper officialTemplateMapper;
    private final AuditService auditService;

    public List<Template> list(String category, String status, String keyword) {
        QueryWrapper<Template> wrapper = new QueryWrapper<>();
        if (category != null && !category.isBlank()) {
            wrapper.eq("category", category);
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq("status", status);
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like("name", keyword);
        }
        wrapper.orderByAsc("category", "name", "version");
        return templateMapper.selectList(wrapper);
    }

    public Template get(Long id) {
        Template template = templateMapper.selectById(id);
        if (template == null) {
            throw BizException.notFound("模板不存在：" + id);
        }
        return template;
    }

    @Transactional
    public Template create(TemplateSaveRequest request) {
        validateCategory(request.category());
        return publish(request.name(), request.category(), request.content(), request.applicableScope(),
                request.officialTemplateId());
    }

    /** 更新模板元信息与启用状态，不修改正文，避免历史合同被追溯修改 */
    public Template update(Long id, TemplateUpdateRequest request) {
        Template template = get(id);
        if (request.name() != null && !request.name().isBlank()) {
            template.setName(request.name());
        }
        if (request.applicableScope() != null) {
            template.setApplicableScope(request.applicableScope());
        }
        if (request.status() != null && !request.status().isBlank()) {
            if (!Set.of("ENABLED", "DISABLED").contains(request.status())) {
                throw BizException.badRequest("模板状态无效");
            }
            template.setStatus(request.status());
        }
        if (request.officialTemplateId() != null) {
            bindOfficialTemplate(template, request.officialTemplateId() <= 0 ? null : request.officialTemplateId());
        }
        if (request.baselineFlag() != null) {
            if (!Set.of(0, 1).contains(request.baselineFlag())
                    || (request.baselineFlag() == 1 && template.getOfficialTemplateId() == null)) {
                throw BizException.badRequest("启用比对基准需要先关联示范文本");
            }
            template.setBaselineFlag(request.baselineFlag());
        }
        templateMapper.updateById(template);
        auditService.record(Consts.AUDIT_EDIT, "template", id, "修改模板：" + template.getName());
        return template;
    }

    /** 发布新版本：同名同分类版本号递增，旧版本停用 */
    @Transactional
    public Template publishVersion(Long id, TemplateVersionRequest request) {
        Template current = get(id);
        return publish(current.getName(), current.getCategory(), request.content(), request.applicableScope(),
                current.getOfficialTemplateId());
    }

    /**
     * 绑定官方示范文本：同步冗余的示范文本元信息，便于列表直接展示 GF 编号与官方下载链接
     * 解绑时清空冗余字段，避免出现“显示为示范文本但已无关联”的不一致数据
     */
    private void bindOfficialTemplate(Template template, Long officialTemplateId) {
        if (officialTemplateId == null) {
            template.setOfficialTemplateId(null);
            template.setOfficialName(null);
            template.setGfNo(null);
            template.setOfficialUrl(null);
            template.setBaselineFlag(0);
            return;
        }
        OfficialTemplate official = officialTemplateMapper.selectById(officialTemplateId);
        if (official == null) {
            throw BizException.notFound("示范文本不存在：" + officialTemplateId);
        }
        template.setOfficialTemplateId(official.getId());
        template.setOfficialName(official.getName());
        template.setGfNo(official.getGfNo());
        template.setOfficialUrl(official.getDocUrl());
        template.setBaselineFlag(1);
    }

    private Template publish(String name, String category, String content, String applicableScope,
                             Long officialTemplateId) {
        Integer max = templateMapper.selectList(new QueryWrapper<Template>()
                        .eq("name", name).eq("category", category)).stream()
                .map(Template::getVersion)
                .max(Integer::compareTo)
                .orElse(0);
        templateMapper.update(null, new UpdateWrapper<Template>()
                .eq("name", name)
                .eq("category", category)
                .set("status", "DISABLED"));
        Template template = new Template();
        template.setName(name);
        template.setCategory(category);
        template.setVersion(max + 1);
        template.setContent(content);
        template.setPlaceholders(JsonUtils.toJson(extractPlaceholders(content)));
        template.setApplicableScope(applicableScope);
        template.setStatus("ENABLED");
        template.setCreatedBy(UserContextHolder.currentUserId());
        template.setBaselineFlag(0);
        bindOfficialTemplate(template, officialTemplateId);
        templateMapper.insert(template);
        auditService.record(Consts.AUDIT_EDIT, "template", template.getId(),
                "发布模板版本：" + name + " v" + template.getVersion());
        return template;
    }

    private void validateCategory(String category) {
        if (!CATEGORIES.contains(category)) {
            throw BizException.badRequest("模板分类不合法：" + category);
        }
    }

    /** 从正文提取占位符清单 */
    public static List<String> extractPlaceholders(String content) {
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(content == null ? "" : content);
        while (matcher.find()) {
            names.add(matcher.group(1).trim());
        }
        return new ArrayList<>(names);
    }
}
