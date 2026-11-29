package com.typinggame.user.controller;

import com.typinggame.dto.friend.FriendRequestDTO;
import com.typinggame.dto.friend.FriendResponseDTO;
import com.typinggame.user.service.FriendService;
import com.typinggame.vo.ResultMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 好友关系公开 API：列表、申请、接受/拒绝与可私信判定。
 * 需登录；关系表归属本服务，出站 Friend*DTO。
 */
@RestController
@RequestMapping("/api/v1/friends")
public class FriendController {

    @Autowired
    private FriendService friendService;

    @GetMapping
    public ResponseEntity<ResultMessage<List<FriendResponseDTO>>> getFriendList() {
        Integer userId = getCurrentUserId();
        List<FriendResponseDTO> friendList = friendService.getFriendList(userId);
        return ResponseEntity.ok(ResultMessage.success(friendList));
    }

    @GetMapping("/search")
    public ResponseEntity<ResultMessage<List<FriendResponseDTO>>> searchUsers(@RequestParam("keyword") String keyword) {
        Integer userId = getCurrentUserId();
        List<FriendResponseDTO> searchResults = friendService.searchUsers(userId, keyword);
        return ResponseEntity.ok(ResultMessage.success(searchResults));
    }

    @PostMapping("/request")
    public ResponseEntity<ResultMessage<FriendRequestDTO>> sendFriendRequest(
            @RequestParam("receiverId") Integer receiverId,
            @RequestParam(value = "applyMessage", required = false) String applyMessage) {
        Integer senderId = getCurrentUserId();
        FriendRequestDTO friendRequest = friendService.sendFriendRequest(senderId, receiverId, applyMessage);
        return ResponseEntity.ok(ResultMessage.success(friendRequest));
    }

    @PatchMapping("/request/{id}")
    public ResponseEntity<ResultMessage<Boolean>> handleFriendRequest(
            @PathVariable("id") Integer id,
            @RequestParam("status") String status) {
        Integer operatorId = getCurrentUserId();
        boolean result;
        if ("accepted".equalsIgnoreCase(status)) {
            result = friendService.acceptFriendRequest(operatorId, id);
        } else if ("rejected".equalsIgnoreCase(status)) {
            result = friendService.rejectFriendRequest(operatorId, id);
        } else {
            throw new IllegalArgumentException("Invalid status");
        }
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    @GetMapping("/blocked")
    public ResponseEntity<ResultMessage<List<FriendResponseDTO>>> getBlockedList() {
        return ResponseEntity.ok(ResultMessage.success(friendService.getBlockedList(getCurrentUserId())));
    }

    @PostMapping("/{friendId}/block")
    public ResponseEntity<ResultMessage<Boolean>> blockFriend(@PathVariable("friendId") Integer friendId) {
        friendService.blockFriend(getCurrentUserId(), friendId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    @DeleteMapping("/{friendId}/block")
    public ResponseEntity<ResultMessage<Boolean>> unblockFriend(@PathVariable("friendId") Integer friendId) {
        friendService.unblockFriend(getCurrentUserId(), friendId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    @GetMapping("/request")
    public ResponseEntity<ResultMessage<List<FriendRequestDTO>>> getFriendRequests() {
        Integer userId = getCurrentUserId();
        List<FriendRequestDTO> friendRequests = friendService.getFriendRequests(userId);
        return ResponseEntity.ok(ResultMessage.success(friendRequests));
    }

    @DeleteMapping("/{friendId}")
    public ResponseEntity<ResultMessage<Boolean>> deleteFriend(@PathVariable("friendId") Integer friendId) {
        Integer userId = getCurrentUserId();
        boolean result = friendService.deleteFriend(userId, friendId);
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }
}