package com.zxf.ticketdispatcher.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserStatsResponse {

    private Long   id;
    private String name;
    private String email;
    private String role;
    private Integer currentLoad;
    private Double  rating;

    /** 满载状态 */
    private boolean overloaded;
    /** 待分配能力评分（越低越空闲）× 好评率加权 */
    private Double  score;
}
