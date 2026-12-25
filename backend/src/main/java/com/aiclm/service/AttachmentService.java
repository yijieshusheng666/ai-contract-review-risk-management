package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.UserContextHolder;
import com.aiclm.config.AppProperties;
import com.aiclm.dto.PerformanceDtos.AttachmentVO;
import com.aiclm.entity.Contract;
import com.aiclm.entity.ContractAttachment;
import com.aiclm.mapper.ContractAttachmentMapper;
import com.aiclm.mapper.ContractMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;

/**
 * 合同附件与凭证：本地磁盘存储（对象存储不可用时的本地缓存方案）
 */
@Service
@RequiredArgsConstructor
public class AttachmentService {

    private final ContractAttachmentMapper attachmentMapper;
    private final ContractMapper contractMapper;
    private final DataScopeService dataScopeService;
    private final AppProperties props;
    private final AuditService auditService;

    public AttachmentVO upload(Long contractId, MultipartFile file, String category) {
        Contract contract = requireContract(contractId);
        dataScopeService.assertContractAccess(contract);
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("上传文件为空");
        }
        String original = StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "file";
        String safeName = original.replaceAll("[\\\\/:*?\"<>|]", "_");
        // 存储根目录解析为绝对路径，避免相对路径落到容器临时目录
        Path dir = Paths.get(props.getStorage().getRoot()).toAbsolutePath().normalize()
                .resolve("contract_" + contractId);
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(UUID.randomUUID() + "_" + safeName);
            file.transferTo(target.toFile());
            ContractAttachment attachment = new ContractAttachment();
            attachment.setContractId(contractId);
            attachment.setCategory(category == null || category.isBlank() ? Consts.ATTACHMENT : category);
            attachment.setFileName(safeName);
            attachment.setFilePath(target.toAbsolutePath().toString());
            attachment.setFileSize(file.getSize());
            attachment.setContentType(file.getContentType());
            attachment.setUploadedBy(UserContextHolder.require().getUserId());
            attachmentMapper.insert(attachment);
            auditService.record(Consts.AUDIT_EDIT, "attachment", attachment.getId(),
                    "上传附件：" + safeName + "（合同 " + contract.getContractNo() + "）");
            return toVO(attachment);
        } catch (IOException e) {
            throw BizException.error("附件保存失败：" + e.getMessage());
        }
    }

    public List<AttachmentVO> list(Long contractId) {
        Contract contract = requireContract(contractId);
        dataScopeService.assertContractAccess(contract);
        return attachmentMapper.selectList(new QueryWrapper<ContractAttachment>()
                        .eq("contract_id", contractId).orderByAsc("id")).stream()
                .map(this::toVO)
                .toList();
    }

    public ContractAttachment require(Long id) {
        ContractAttachment attachment = attachmentMapper.selectById(id);
        if (attachment == null) {
            throw BizException.notFound("附件不存在：" + id);
        }
        return attachment;
    }

    public ContractAttachment requireAccessible(Long id) {
        ContractAttachment attachment = require(id);
        dataScopeService.assertContractAccess(requireContract(attachment.getContractId()));
        return attachment;
    }

    private Contract requireContract(Long contractId) {
        Contract contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw BizException.notFound("合同不存在：" + contractId);
        }
        return contract;
    }

    private AttachmentVO toVO(ContractAttachment attachment) {
        return new AttachmentVO(attachment.getId(), attachment.getContractId(), attachment.getCategory(),
                attachment.getFileName(), attachment.getFileSize(), attachment.getContentType(),
                DateUtils.format(attachment.getCreatedAt()));
    }
}
