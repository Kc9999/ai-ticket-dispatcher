package com.zxf.ticketdispatcher.mapper;

import com.zxf.ticketdispatcher.dto.request.CreateTicketRequest;
import com.zxf.ticketdispatcher.dto.request.CreateUserRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateTicketRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateUserRequest;
import com.zxf.ticketdispatcher.dto.response.TicketResponse;
import com.zxf.ticketdispatcher.dto.response.UserResponse;
import com.zxf.ticketdispatcher.entity.Ticket;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.enums.TicketCategory;
import com.zxf.ticketdispatcher.enums.TicketPriority;
import com.zxf.ticketdispatcher.enums.TicketStatus;

import java.util.Optional;

public class EntityMapper {

    public static Ticket toEntity(CreateTicketRequest request) {
        Ticket ticket = new Ticket();
        ticket.setTitle(request.getTitle());
        ticket.setDescription(request.getDescription());
        ticket.setStatus(TicketStatus.OPEN.name());
        ticket.setPriority(Optional.ofNullable(request.getPriority()).orElse(TicketPriority.MEDIUM.name()));
        ticket.setCategory(Optional.ofNullable(request.getCategory()).orElse(TicketCategory.TASK.name()));
        ticket.setCreatorName(request.getCreatorName());
        ticket.setAssigneeId(request.getAssigneeId());
        return ticket;
    }

    public static void updateEntity(Ticket ticket, UpdateTicketRequest request) {
        ticket.setTitle(request.getTitle());
        ticket.setDescription(request.getDescription());
        if (request.getStatus() != null) {
            ticket.setStatus(request.getStatus());
        }
        if (request.getPriority() != null) {
            ticket.setPriority(request.getPriority());
        }
        if (request.getCategory() != null) {
            ticket.setCategory(request.getCategory());
        }
        ticket.setCreatorName(request.getCreatorName());
        // assigneeId 由调用方管理时显式设置，此处不清空
        // 详见 TicketService.update()
    }

    public static TicketResponse toResponse(Ticket ticket) {
        TicketResponse resp = new TicketResponse();
        resp.setId(ticket.getId());
        resp.setTitle(ticket.getTitle());
        resp.setDescription(ticket.getDescription());
        resp.setStatus(ticket.getStatus());
        resp.setPriority(ticket.getPriority());
        resp.setCategory(ticket.getCategory());
        resp.setCreatorName(ticket.getCreatorName());
        resp.setAssigneeId(ticket.getAssigneeId());
        resp.setAssigneeName(ticket.getAssigneeName());
        resp.setAssignmentStrategy(ticket.getAssignmentStrategy());
        resp.setCreatedAt(ticket.getCreatedAt());
        resp.setUpdatedAt(ticket.getUpdatedAt());
        return resp;
    }

    public static User toEntity(CreateUserRequest request) {
        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setRole(request.getRole() != null ? request.getRole() : "AGENT");
        return user;
    }

    public static void updateEntity(User user, UpdateUserRequest request) {
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        if (request.getRole() != null) {
            user.setRole(request.getRole());
        }
    }

    public static UserResponse toResponse(User user) {
        UserResponse resp = new UserResponse();
        resp.setId(user.getId());
        resp.setName(user.getName());
        resp.setEmail(user.getEmail());
        resp.setUsername(user.getUsername());
        resp.setRole(user.getRole());
        resp.setCurrentLoad(user.getCurrentLoad());
        resp.setRating(user.getRating());
        resp.setCreatedAt(user.getCreatedAt());
        resp.setUpdatedAt(user.getUpdatedAt());
        return resp;
    }
}
