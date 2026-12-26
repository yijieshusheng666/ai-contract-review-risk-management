package com.aiclm.service;

import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.UserContextHolder;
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

import java.util.List;

/**
 * 合同附件与凭证：本地磁盘存储（对象存储不可用时的本地缓存方案）
 */
@Service
@RequiredArgsConstructor
public class AttachmentService {

    private final ContractAttachmentMapper attachmentMapper;
    private final ContractMapper contractMapper;
    private final DataScopeService dataScopeService;
    private final FileStorage storage;
    private final AuditService auditService;

    @org.springframework.transaction.annotation.Transactional
    public AttachmentVO upload(Long contractId, MultipartFile file, String category) {
        Contract contract = contractMapper.lock(contractId);
        dataScopeService.assertContractAccess(contract);
        if (Consts.ARCHIVED.equals(contract.getStatus()) || Consts.TERMINATED.equals(contract.getStatus())) {
            throw BizException.conflict("已归档或终止的合同不允许上传附件");
        }
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("上传文件为空");
        }
        String original = StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "file";
        String safeName = original.replaceAll("[\\\\/:*?\"<>|]", "_");
        ContractAttachment attachment = new ContractAttachment();
        attachment.setContractId(contractId);
        attachment.setCategory(category == null || category.isBlank() ? Consts.ATTACHMENT : category);
        attachment.setFileName(safeName);
        attachment.setFilePath(storage.save("contract_" + contractId, file));
        attachment.setFileSize(file.getSize());
        attachment.setContentType(file.getContentType());
        attachment.setUploadedBy(UserContextHolder.require().getUserId());
        attachmentMapper.insert(attachment);
        auditService.record(Consts.AUDIT_EDIT, "attachment", attachment.getId(),
                "上传附件：" + safeName + "（合同 " + contract.getContractNo() + "）");
        return toVO(attachment);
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
        auditService.record(Consts.AUDIT_VIEW_CONTRACT, "attachment", id, "下载合同附件");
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
