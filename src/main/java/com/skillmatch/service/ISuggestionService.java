package com.skillmatch.service;

import com.skillmatch.domain.vo.SuggestionVO;

import java.util.List;

/** 搜索建议服务 */
public interface ISuggestionService {
    /** 根据前缀返回搜索建议候选词（技能/爱好/用户昵称） */
    List<SuggestionVO> suggest(String prefix);
}
