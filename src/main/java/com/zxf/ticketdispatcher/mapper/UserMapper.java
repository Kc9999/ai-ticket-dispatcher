package com.zxf.ticketdispatcher.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zxf.ticketdispatcher.entity.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {
}
