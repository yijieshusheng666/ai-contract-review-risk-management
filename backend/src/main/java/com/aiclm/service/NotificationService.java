package com.aiclm.service;

import com.aiclm.common.BizException;
import com.aiclm.common.DateUtils;
import com.aiclm.common.PageResult;
import com.aiclm.common.UserContextHolder;
import com.aiclm.dto.PerformanceDtos.NotificationVO;
import com.aiclm.entity.Notification;
import com.aiclm.mapper.NotificationMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内消息：审批提醒、预警兜底、归档提示、周度风险通报
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationMapper notificationMapper;

    public void create(Long receiverId, String type, String title, String content, String targetType, Long targetId) {
        Notification notification = new Notification();
        notification.setReceiverId(receiverId);
        notification.setType(type);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setTargetType(targetType);
        notification.setTargetId(targetId);
        notificationMapper.insert(notification);
    }

    public boolean exists(String type, String targetType, Long targetId, Long receiverId) {
        Long count = notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("type", type)
                .eq("target_type", targetType)
                .eq("target_id", targetId)
                .eq("receiver_id", receiverId));
        return count != null && count > 0;
    }

    public PageResult<NotificationVO> listForCurrentUser(int page, int size, Boolean unreadOnly) {
        Long userId = UserContextHolder.require().getUserId();
        QueryWrapper<Notification> wrapper = new QueryWrapper<Notification>().eq("receiver_id", userId);
        if (Boolean.TRUE.equals(unreadOnly)) {
            wrapper.isNull("read_at");
        }
        wrapper.orderByDesc("id");
        Page<Notification> result = notificationMapper.selectPage(new Page<>(page, size), wrapper);
        List<NotificationVO> list = result.getRecords().stream()
                .map(n -> new NotificationVO(n.getId(), n.getType(), n.getTitle(), n.getContent(),
                        n.getTargetType(), n.getTargetId(), DateUtils.format(n.getReadAt()),
                        DateUtils.format(n.getCreatedAt())))
                .toList();
        return new PageResult<>(result.getTotal(), list);
    }

    public void markRead(Long id) {
        Notification notification = notificationMapper.selectById(id);
        if (notification == null) {
            throw BizException.notFound("消息不存在：" + id);
        }
        Long userId = UserContextHolder.require().getUserId();
        if (!userId.equals(notification.getReceiverId())) {
            throw BizException.forbidden("无权限操作该消息");
        }
        notification.setReadAt(LocalDateTime.now());
        notificationMapper.updateById(notification);
    }
}
