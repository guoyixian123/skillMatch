package com.skillmatch.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.skillmatch.constants.RedisConstant;
import com.skillmatch.domain.po.HobbyTag;
import com.skillmatch.domain.po.Post;
import com.skillmatch.domain.po.SkillTag;
import com.skillmatch.domain.po.User;
import com.skillmatch.domain.vo.SuggestionVO;
import com.skillmatch.mapper.HobbyTagMapper;
import com.skillmatch.mapper.PostMapper;
import com.skillmatch.mapper.SkillTagMapper;
import com.skillmatch.mapper.UserMapper;
import com.skillmatch.service.ISuggestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import static com.skillmatch.constants.RedisConstant.SUGGEST_CACHE_KEY;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 搜索建议服务 — SQL LIKE 'kw%' 前缀匹配 + Redis 缓存（Cache Aside 模式）
 * <p>
 * 链路：Redis 查缓存 → 命中直接返回（1ms）
 *      MySQL LIKE 'kw%' 走索引（<3ms）→ 写回 Redis TTL 60s
 * <p>
 * LIKE 'kw%' 能利用 B+ 树索引的有序性（范围扫描），
 * LIKE '%kw%' / '%kw' 无法走索引（全表扫描），这是本方案的核心前提。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SuggestionServiceImpl implements ISuggestionService {

    private final SkillTagMapper skillTagMapper;
    private final HobbyTagMapper hobbyTagMapper;
    private final UserMapper userMapper;
    private final PostMapper postMapper;
    private final StringRedisTemplate redisTemplate;

    private static final long CACHE_TTL_SEC = 60;

    @Override
    public List<SuggestionVO> suggest(String prefix) {
        if (prefix == null || prefix.isBlank() || prefix.length() > 20) {
            return List.of();
        }
        String kw = prefix.trim();
        String cacheKey = SUGGEST_CACHE_KEY + kw.toLowerCase();

        // ① Redis 查缓存 —— Cache Aside 第一层
        try {
            String cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                return JSONUtil.toList(cached, SuggestionVO.class);
            }
        } catch (Exception e) {
            log.debug("Redis 缓存读取异常，降级查 DB: {}", e.getMessage());
        }

        // ② MySQL LIKE 'kw%' 前缀匹配 —— 走索引，B+ 树范围扫描
        List<SuggestionVO> result = new ArrayList<>(10);

        // 技能标签，最多 5 条
        skillTagMapper.selectList(
                new LambdaQueryWrapper<SkillTag>()
                        .likeRight(SkillTag::getName, kw)
                        .orderByAsc(SkillTag::getSortOrder)
                        .last("LIMIT 5")
        ).forEach(tag -> result.add(new SuggestionVO(tag.getName(), "skill", null)));

        // 爱好标签，最多 3 条
        hobbyTagMapper.selectList(
                new LambdaQueryWrapper<HobbyTag>()
                        .likeRight(HobbyTag::getName, kw)
                        .orderByAsc(HobbyTag::getSortOrder)
                        .last("LIMIT 3")
        ).forEach(tag -> result.add(new SuggestionVO(tag.getName(), "hobby", tag.getIcon())));

        // 用户昵称（只查活跃用户 status=1），最多 2 条，按最近登录排序
        userMapper.selectList(
                new LambdaQueryWrapper<User>()
                        .likeRight(User::getName, kw)
                        .eq(User::getStatus, 1)
                        .orderByDesc(User::getLastLoginAt)
                        .last("LIMIT 2")
        ).forEach(u -> result.add(new SuggestionVO(u.getName(), "user", u.getAvatarUrl())));

        // 帖子标题，最多 2 条，按最新发布排序
        postMapper.selectList(
                new LambdaQueryWrapper<Post>()
                        .likeRight(Post::getTitle, kw)
                        .orderByDesc(Post::getCreatedAt)
                        .last("LIMIT 2")
        ).forEach(p -> result.add(new SuggestionVO(p.getTitle(), "post", null)));

        // ③ 写回 Redis —— 缓存空值也存，防穿透
        try {
            redisTemplate.opsForValue().set(
                    cacheKey,
                    JSONUtil.toJsonStr(result),
                    CACHE_TTL_SEC, TimeUnit.SECONDS
            );
        } catch (Exception e) {
            log.debug("Redis 写缓存失败: {}", e.getMessage());
        }

        return result;
    }
}
