# IM 模块大版本规划：群聊(完整版)、语音消息、转发、引用回复、搜索+定位、免打扰、自定义表情包

## 当前进度（断点续作）

**全部 5 个批次已完成并验证（2026-12-01）**：

- 批次①（后端群聊地基）：V3 迁移、ChatGroup/ChatGroupMember/UserSticker 实体+仓库、GroupService、SendMessageService.sendGroupMessage、ConversationSupport/ConversationQueryService、MessageReadService、RecallMessageService、WS ACTION_CHAT 群分支、GroupController、MessageController 群/会话端点，`mvn -o test` 通过。
- 批次②（后端功能）：引用（quotePreview 快照）、转发、搜索+around 定位、免打扰 PATCH、整会话已读、语音 kind=7 / 表情包 kind=8 上传校验、StickerController CRUD+排序、`MessageSearchService`、`ConversationSettingService`；72 tests 全过；verify-migrations 7/7。
- 批次③（前端地基）：types/services（群+转发+搜索+免打扰+表情包+附件 kind）、路由 `chat/group/:groupId`（social.tsx + buildRoutes alias）、useChatSession 双形态、ChatPage 群形态、MessageCenter 群会话行。
- 批次④（前端功能）：语音录制/播放（useVoiceRecorder+VoiceBubble）、@提及（mentions.ts 解析+候选弹层）、引用条+消息 hover 引用/转发按钮+ForwardDialog、SearchDialog+?msg= 锚点定位高亮（data-mid）、会话行免打扰开关、StickerPanel（内置 emoji char + 表情包上传）、GroupDialogs（CreateGroupDialog+GroupManageDialog）。npm test 52/52 + build 通过。
- 批次⑤（收尾）：README（根）社交系统章节重写+API 路由表、app-64 README、backend-structure-spec chat-svc 表数 4→7；后端 `mvn -o test` 全量回归通过。

**实施期修正的契约偏差（后续开发注意）**：
1. 会话级接口（before/read/mute/around）按 `user_conversation.id` **自增主键**定位；`target_user_id=-groupId` 只是行内编码。前端 useChatSession 用 `convRowIdRef` 从 `getConversations()` 解析行主键，群初始化解析、搜索直进懒解析。
2. 内置表情改为 `{id, char, label}`，发送 content 为 emoji 字符本身；旧消息 content=sticker id 的仍走 `stickerSrc` img 渲染兼容。
3. 后端 GroupDTO JSON 字段是 `id` 非 groupId；WS 群帧为扁平 `{type:'GROUP',groupId,time}`。
4. `GET /conversation/{id}/before` 传 `beforeId=0` 返回空；首屏必须缺省不传。

批次②③④⑤原计划细节见下文各节。

## Context

当前 IM 仅支持好友单聊（文本/内置表情/图片/文件），架构为「每成员一行会话 + 每条消息写入相关者各自会话行」。本次新增 7 项功能，横跨 DB、后端 chat-svc、WS 协议、前端 app-64。用户已确认：群聊做**完整版**（建群/邀请/移除/退群/解散/@提及/群公告/群主禁言），搜索做**全局搜索+消息定位高亮**。

## 核心架构决策

1. **群消息存储沿用「每成员一行」模式**（与单聊双写同构，改动最小）：群发一条消息 = 每个成员各写一行 `friend_chat_message`（`receiver_id=0` 哨兵标识群消息），各自的 `user_conversation` 行承载未读数/免打扰/置顶。50 人封顶。
2. **会话表泛化**：`user_conversation` 加 `conv_type`（1单聊/2群聊）、`group_id`（群行专用，单聊 NULL）、`has_mention`（@我未读标记）；新 UK `(user_id, group_id)`。
3. **消息表扩展**：`friend_chat_message` 加 `quote_message_id`、`quote_preview`（引用快照，撤回后不回写）、`mention_user_ids`（逗号分隔，"all"=全体）。
4. **附件类型扩展**：`chat_attachment.kind` 增 7=语音（≤2MB，前端限 60s）、8=表情包（≤1MB png/gif/webp）；新表 `user_sticker` 管理个人表情。
5. **未读统计口径统一**：`countByConversationIdAndReceiverIdAndReadStatus` 改为 `countByConversationIdAndSenderIdNotAndReadStatus`（单聊行为兼容，群行 receiver=0 也能统计）。
6. **群成员资料**：user-svc 新增 internal 批量接口 `POST /api/v1/internal/user/profiles/batch`，chat-svc `UserProfileClient` 加批量方法（群成员昵称头像、消息 senderName 用）。

## 数据库（chat-svc `V3__group_voice_quote_sticker.sql`）

```sql
CREATE TABLE chat_group (id PK AI, name VARCHAR(50) NN, owner_id INT NN,
  announcement VARCHAR(500) DEF '', create_time, update_time, KEY(owner_id));
CREATE TABLE chat_group_member (id PK AI, group_id NN FK→chat_group ON DELETE CASCADE,
  user_id NN, role INT NN DEF 2 /*1owner/2member*/, is_muted TINYINT(1) DEF 0,
  join_time, UNIQUE(group_id,user_id), KEY(user_id));
CREATE TABLE user_sticker (id PK AI, user_id NN, attachment_id NN, sort_order DEF 0,
  create_time, UNIQUE(user_id,attachment_id), KEY(user_id));
ALTER TABLE user_conversation ADD conv_type TINYINT(1) NN DEF 1, ADD group_id INT NULL,
  ADD has_mention TINYINT(1) NN DEF 0, ADD UNIQUE uk_user_conversation_user_group(user_id,group_id);
ALTER TABLE friend_chat_message ADD quote_message_id INT NULL, ADD quote_preview VARCHAR(200) NULL,
  ADD mention_user_ids VARCHAR(500) NULL;
```
含回滚 DROP 说明与兼容性注释（同 V2 风格）。

## 后端（chat-svc）

**新实体/仓库**：`ChatGroup`、`ChatGroupMember`、`UserSticker` + 3 个 repository。

**MessagePolicy 扩展**（`support/im/MessagePolicy.java`）：`TYPE_VOICE=7`、`TYPE_STICKER=10`（content=attachmentId）；`resolveType` 加 `"voice"`、`"sticker"`；表注释同步。

**新服务（`service/application/`）**：
- `GroupService`：createGroup(name, memberIds)（上限50，建各成员会话行）、invite、removeMember（owner）、quit、disband、setAnnouncement、setMemberMute（owner，不可禁 owner）、getMyGroups、getMembers（批量拉昵称头像）；每次成员/公告变更经 `ImEventBus.publish` 推 `GROUP_SYNC` 给全体成员触发前端刷新。
- `SendMessageService.sendGroupMessage(...)`：成员+禁言校验 → 逐成员会话行取号落库（事务+V2 唯一键重试复用）→ @提及写 mention_user_ids 并置对方会话行 `has_mention=1` → 更新各会话 last_message → 扇出推送。
- `QuoteSupport`：校验 quoteMessageId 属于可见会话，生成 quote_preview（`[语音]`/`[图片]`/`[文件]`/文本截断）。
- `ForwardService.forwardTo(userId, messageId, targetUserId?, targetGroupId?)`：原消息可见性校验（sender/receiver/群成员）→ 新 clientMsgId 复制 content/type/附件引用 → 走 send/sendGroupMessage。
- `MessageSearchService`：`search(userId, keyword, limit=50)`（本用户全部会话 id IN + content LIKE + isRecall=false，按 sendTime desc）；`around(conversationId, messageId, before=10, after=10)` 供定位。
- `ConversationSettingService`：`setMute(userId, conversationId, mute)`（归属校验，复用已有 `is_mute` 字段）。
- `StickerService`：upload（复用 `ChatAttachmentService`，限 png/gif/webp ≤1MB，kind=8）、listMy、delete（归属校验）。

**现有服务适配**：
- `ConversationQueryService.getConversations`：单聊行+群行合并输出；群行填充 groupName、conversationType=2、hasMention、isMute；成员资料走批量接口。
- `RecallMessageService`：按 `findBySenderIdAndClientMsgId` 批量撤回 N 行（群消息天然多行），推送不变。
- `MessageReadService`：未读统计改 `SenderIdNot` 口径；`markAsReadByFriend` 仅单聊。
- `OvernightImWebSocketHandler` chat action：入参二选一 `receiverId` / `groupId`；群消息推送 targets=全体成员 id。
- `ChatAttachmentService`：kind 判定加 audio/*→7；`requireForSend` 支持新 kind。
- `MessageDtoMapper`/`MessageDTO`（kernel）：加 `conversationType`、`groupId`、`groupName`、`quoteMessageId`、`quotePreview`、`mentionUserIds`、`hasMention`、`isMute`（会话承载场景）。

**ImContracts**（kernel）：加 `TYPE_GROUP_SYNC="GROUP"`；WS chat 帧契约补 groupId/quoteMessageId/mentionUserIds 字段说明。

**新增 REST（MessageController 及新 GroupController/StickerController）**：
```
POST/GET /api/v1/groups；GET /api/v1/groups/{id}/members
POST /api/v1/groups/{id}/members；DELETE /api/v1/groups/{id}/members/{userId}
DELETE /api/v1/groups/{id}/quit；DELETE /api/v1/groups/{id}
PATCH /api/v1/groups/{id}/announcement；PATCH /api/v1/groups/{id}/members/{userId}/mute
POST /api/v1/messages（body 加 groupId/quoteMessageId/mentionUserIds，与 receiverId 二选一）
POST /api/v1/messages/forward {messageId, targetUserId?, targetGroupId?}
GET  /api/v1/messages/search?keyword=&limit=
GET  /api/v1/messages/conversation/{id}/around?messageId=&before=&after=
PATCH /api/v1/messages/conversation/{conversationId}/mute {mute}
POST/GET/DELETE /api/v1/stickers[/{attachmentId}]；语音上传复用 POST /messages/attachments
```

**user-svc**：新增 internal 端点 `POST /api/v1/internal/user/profiles/batch {userIds[]}`（返回基础资料列表），同步 README 接口文档；网关不变（internal 不暴露）。

## 前端（app-64）

**类型与服务**：`types/database.ts` 扩展 MessageDTO/新增 ChatGroupDTO、GroupMemberDTO、UserStickerDTO；`services/social.ts` 加 groups/search/around/mute/forward/stickers 全套函数，`sendMessage` 参数扩展。

**路由**：`workbench/apps/social.tsx` 加 `chat/group/:groupId`；`buildRoutes.tsx` 加别名 `/chat/group/:groupId`。

**features/im 改造**：
- `useChatSession.ts` 重构为 `useConversation(target: {type:'friend'|'group', id})`：统一 conversationId 维度拉历史/已读/撤回/typing（typing 仅单聊）；发送按 target 分派单聊/群聊帧；支持 `locateMessageId`（进入时调 around 渲染上下文+滚动高亮）。
- 新文件：`voiceRecorder.ts`（MediaRecorder 封装：开始/停止/取消/时长/权限失败提示，≤60s）、`VoiceBubble.tsx`（播放/暂停+时长）、`ForwardDialog.tsx`（选目标会话：单聊+群搜索）、`StickerPanel.tsx`（内置5个+「我的表情」上传/删除/发送）、`QuoteBar.tsx`、`GroupManageDialog.tsx`（成员列表/邀请/移除/禁言/公告编辑）。

**页面**：
- `ChatPage.tsx`：双形态（friendId/groupId）；消息 hover 操作菜单（回复/转发/撤回，2 分钟内）；引用条渲染+输入框上方待引用预览；语音按钮与录音浮层；@提及（输入@弹成员选择，消息内高亮）；群头部（群名/人数/公告/管理入口/免打扰开关）；`type=voice`/`type=sticker` 渲染分支。
- `MessageCenterPage.tsx`：顶部搜索框（结果按会话分组，点击跳转并带 locateMessageId）；会话项显示群标识/群名、免打扰铃铛斜杠、@我 红点；处理 GROUP_SYNC 事件刷新。
- 免打扰效果：会话项红点变灰、不弹全局提示（未读数照常）。

## 实施批次（每批独立可验证）

1. **后端地基**：V3 迁移 + 3 实体/仓库 + GroupService + sendGroupMessage + 会话列表归一 + WS 群推送 + user-svc 批量接口 + 单测。
2. **后端功能**：引用/转发/搜索/around/免打扰/语音与表情 kind + 端点 + 单测。
3. **前端地基**：类型/服务函数/群路由/useConversation 重构/ChatPage 群形态/MessageCenter 群会话。
4. **前端功能**：语音录制播放、@提及、引用/转发 UI、搜索+定位 UI、免打扰开关、StickerPanel、GroupManageDialog。
5. **收尾**：文档（chat-svc README 接口清单、user-svc internal 接口、kernel WS 契约说明）+ 全量验证。

## 明确不做

群自定义头像、群名片/群昵称、群已读回执列表、实时语音通话、转发附言、消息多选、全量 FULLTEXT 索引（LIKE 够用，量大再演进）。

## 验证

- `mvn -o test`（JDK22，含 ArchitectureTest；新增 GroupServiceTest、群消息/搜索/转发/引用/免打扰单测）
- `typingGame/deploy/verify-migrations.ps1`（V3 空库门禁）
- `cd app-64; npm test && npm run build`（新增 useConversation/voiceRecorder/sticker 组件测试）
- `deploy/smoke.ps1` + 浏览器联调主链路：建群→群聊收发→@提醒→公告/禁言→语音→引用→转发→搜索定位→免打扰→自定义表情
