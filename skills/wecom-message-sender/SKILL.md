---
name: wecom-message-sender
description: Use this skill when the user wants to send a message or local image to a WeCom (企业微信) user or group through the configured intelligent bot, forward an uploaded image by mediaId, or asks which WeCom conversations are available. Supports proactive Markdown and image messages over the bot WebSocket connection.
---

# 企业微信消息发送

使用已注册的工具，不要编写临时脚本，也不要索要或输出 Bot Secret。

## 工具

- `wecom_list_chats`：列出本次服务运行期间发现的用户和群会话。
- `wecom_send_markdown`：向指定会话发送 Markdown 消息。
- `wecom_upload_image`：上传本地 PNG、JPG/JPEG 或 GIF 图片，返回 `mediaId`。
- `wecom_send_image`：将已有 `mediaId` 的图片发送到指定会话。

## 调用顺序

1. 如果用户没有提供准确的会话 ID，先调用 `wecom_list_chats`。
2. 从结果中选择目标：
   - 单聊：`chatId` 为用户的 `userid`，`chatType="single"`。
   - 群聊：`chatId` 为回调中的 `chatid`，`chatType="group"`。
3. 文本消息调用 `wecom_send_markdown`。
4. 本地图片先调用 `wecom_upload_image(imagePath=...)`，再使用返回的 `mediaId` 调用 `wecom_send_image`。已有有效 `mediaId` 时直接发送，不要重复上传。
5. 只有工具返回“发送成功”时，才能告诉用户消息已发送；失败时原样说明原因，不要反复重试。

用户已明确指定消息内容和目标时可直接发送；目标、内容或本地图片路径不明确时先确认，不要猜测接收人，不要虚构 `mediaId`。

## 会话发现限制

- 如果列表为空，让用户先私聊机器人，或在目标群中 @机器人 发一条消息，然后重新查询。
- 机器人不能主动枚举企业全部成员或群聊，只能收集本次运行期间收到的回调。
- 主动推送的前提是目标用户或群会话中曾有人给机器人发过消息。
- `headers.req_id` 是单次请求关联 ID，不是会话 ID，也不是 `chatId` 参数。

## 消息限制

- 文本主动推送使用 Markdown，不支持普通 `text` 类型；内容最长 20480 个 UTF-8 字节。
- 图片支持 PNG、JPG/JPEG、GIF，大小为 5 字节至 10 MiB；`mediaId` 有效期为 3 天。
- 回复和主动推送合计每会话最多 30 条/分钟、1000 条/小时。
