package com.aiclm.service;

import com.aiclm.common.BizException;
import com.aiclm.common.UserContextHolder;
import com.aiclm.entity.SysConfig;
import com.aiclm.mapper.SysConfigMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 系统配置：业务阈值与开关外置，由管理员维护
 */
@Service
@RequiredArgsConstructor
public class ConfigService {

    private final SysConfigMapper configMapper;

    public List<SysConfig> listAll() {
        return configMapper.selectList(new QueryWrapper<SysConfig>().orderByAsc("config_key"));
    }

    public String getString(String key, String defaultValue) {
        SysConfig config = configMapper.selectOne(new QueryWrapper<SysConfig>().eq("config_key", key));
        return config == null ? defaultValue : config.getConfigValue();
    }

    public int getInt(String key, int defaultValue) {
        String value = getString(key, null);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String value = getString(key, null);
        return value == null ? defaultValue : Boolean.parseBoolean(value.trim());
    }

    public SysConfig update(String key, String value) {
        SysConfig config = configMapper.selectOne(new QueryWrapper<SysConfig>().eq("config_key", key));
        if (config == null) {
            throw BizException.notFound("配置项不存在：" + key);
        }
        config.setConfigValue(value);
        config.setUpdatedBy(UserContextHolder.currentUserId());
        configMapper.updateById(config);
        return config;
    }
}
