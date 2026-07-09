package com.zxf.ticketdispatcher.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zxf.ticketdispatcher.entity.Ticket;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TicketMapper extends BaseMapper<Ticket> {
}
