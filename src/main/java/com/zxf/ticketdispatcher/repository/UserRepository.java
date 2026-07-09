package com.zxf.ticketdispatcher.repository;

import com.zxf.ticketdispatcher.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
}
