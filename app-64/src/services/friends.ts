/**
 * friends 域 HTTP 封装（归属 user-svc）：好友列表、搜索、申请、拉黑。
 * 仅通过 db/client 的 apiClient 访问后端；消息与群聊接口见 services/im。
 */
import { apiClient } from '@/db/client';
import type {
  FriendResponseDTO,
  FriendRequestDTO,
} from '@/types/database';

export async function getFriendList(): Promise<FriendResponseDTO[]> {
  const response = await apiClient.get('/friends');
  return response.data.data || [];
}

export async function searchUsers(keyword: string): Promise<FriendResponseDTO[]> {
  const response = await apiClient.get('/friends/search', {
    params: { keyword }
  });
  return response.data.data || [];
}

export async function sendFriendRequest(receiverId: number, applyMessage?: string): Promise<FriendRequestDTO> {
  const response = await apiClient.post('/friends/request', null, {
    params: { receiverId, applyMessage: applyMessage?.trim() || undefined }
  });
  return response.data.data;
}

export async function handleFriendRequest(requestId: number, status: 'accepted' | 'rejected'): Promise<boolean> {
  const response = await apiClient.patch(`/friends/request/${requestId}`, null, {
    params: { status }
  });
  return response.data.data;
}

export async function getFriendRequests(): Promise<FriendRequestDTO[]> {
  const response = await apiClient.get('/friends/request');
  return response.data.data || [];
}

export async function deleteFriend(friendId: number): Promise<boolean> {
  const response = await apiClient.delete(`/friends/${friendId}`);
  return response.data.data;
}

export async function blockFriend(friendId: number): Promise<boolean> {
  const response = await apiClient.post(`/friends/${friendId}/block`);
  return response.data.data;
}

export async function unblockFriend(friendId: number): Promise<boolean> {
  const response = await apiClient.delete(`/friends/${friendId}/block`);
  return response.data.data;
}

export async function getBlockedFriends(): Promise<FriendResponseDTO[]> {
  const response = await apiClient.get('/friends/blocked');
  return response.data.data || [];
}
