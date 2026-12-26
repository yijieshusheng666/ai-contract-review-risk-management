package com.aiclm.service;

import com.aiclm.common.BizException;
import com.aiclm.config.AppProperties;
import com.aiclm.security.StorageCipher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
public class FileStorage {
    private static final Logger log = LoggerFactory.getLogger(FileStorage.class);
    private final Path root;
    private final StorageCipher cipher = new StorageCipher(System.getenv("DATA_KEY"));

    public FileStorage(AppProperties props) {
        root = Path.of(props.getStorage().getRoot()).toAbsolutePath().normalize();
        if (!cipher.enabled()) log.warn("未配置 DATA_KEY，新增合同和附件将以明文存储，仅适合本地演示");
    }

    public String save(String folder, MultipartFile file) {
        Path relative = Path.of(folder, UUID.randomUUID() + (cipher.enabled() ? ".gcm" : ".bin"));
        Path target = root.resolve(relative);
        try {
            Files.createDirectories(target.getParent());
            if (cipher.enabled()) {
                Files.write(target, cipher.encrypt(file.getBytes(), folder));
            } else {
                file.transferTo(target);
            }
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) removePartial(target);
                    }
                });
            }
            return relative.toString().replace('\\', '/');
        } catch (IOException e) {
            removePartial(target);
            log.error("写入附件失败", e);
            throw BizException.error("附件保存失败，请检查存储目录");
        }
    }

    public Resource resource(String folder, String stored) {
        // 旧库保存绝对路径，恢复时按所属合同目录和原始文件名重定位。
        Path name = Path.of(stored.replace('\\', '/')).getFileName();
        Path dir = root.resolve(folder);
        Path target = dir.resolve(name).normalize();
        if (!dir.equals(target.getParent()) || !Files.isRegularFile(target) || Files.isSymbolicLink(target)) {
            throw BizException.notFound("附件文件不存在，请检查备份或存储目录");
        }
        if (!name.toString().matches("[0-9a-f-]{36}\\.gcm")) return new FileSystemResource(target);
        try {
            return new ByteArrayResource(cipher.decrypt(Files.readAllBytes(target), folder));
        } catch (IOException e) {
            throw BizException.error("读取附件失败");
        }
    }

    private void removePartial(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("附件清理失败", e);
        }
    }
}
