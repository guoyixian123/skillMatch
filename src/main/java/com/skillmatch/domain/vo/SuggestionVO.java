package com.skillmatch.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 搜索建议项 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SuggestionVO {
    /** 建议词 */
    private String value;
    /** 类型：skill / hobby / user */
    private String type;
    /** 图标（hobby 用 icon/emoji，user 用 avatarUrl） */
    private String icon;
}
