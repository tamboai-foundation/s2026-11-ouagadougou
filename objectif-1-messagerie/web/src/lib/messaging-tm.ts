import {
  tmConversations,
  tmMessages,
  tmSendMessage,
  tmEditMessage,
  tmRemoveMessage,
  tmReactMessage,
  tmMarkRead,
  tmSetPinned,
  tmSetMuted,
  tmSetArchived,
  tmCreateConversation,
} from './tm'

import type { Conversation, Message, MessagingBridge } from './types'

export class MessagingBridgeTM implements MessagingBridge {
  private listeners = new Set<() => void>()

  subscribe(listener: () => void) {
    this.listeners.add(listener)
    return () => this.listeners.delete(listener)
  }

  private emit() {
    this.listeners.forEach((listener) => listener())
  }

  conversations(): Conversation[] {
    return (tmConversations() ?? []) as Conversation[]
  }

  messages(conversationId: number): Message[] {
    return (tmMessages(conversationId) ?? []) as Message[]
  }

  lastMessage(conversationId: number): Message | undefined {
    return [...this.messages(conversationId)]
      .reverse()
      .find((message) => !message.deleted)
  }

  send(
    conversationId: number,
    text: string,
    opts?: { replyToId?: number; attachment?: string },
  ) {
    const id = tmSendMessage(
      conversationId,
      text,
      opts?.replyToId ?? 0,
      opts?.attachment ?? '',
    )

    if (id !== null && id > 0) this.emit()
  }

  edit(messageId: number, text: string) {
    if (tmEditMessage(messageId, text)) this.emit()
  }

  remove(messageId: number) {
    if (tmRemoveMessage(messageId)) this.emit()
  }

  react(messageId: number, emoji: string) {
    if (tmReactMessage(messageId, emoji)) this.emit()
  }

  markRead(conversationId: number) {
    if (tmMarkRead(conversationId)) this.emit()
  }

  setPinned(conversationId: number, value: boolean) {
    if (tmSetPinned(conversationId, value)) this.emit()
  }

  setMuted(conversationId: number, value: boolean) {
    if (tmSetMuted(conversationId, value)) this.emit()
  }

  setArchived(conversationId: number, value: boolean) {
    if (tmSetArchived(conversationId, value)) this.emit()
  }

  createConversation(title: string, targetUserId: number): number {
    if (!title?.trim() || !targetUserId) return 0
    const id = tmCreateConversation(title?.trim(), targetUserId)
    if (id !== null && id > 0) this.emit()
    return id ?? 0
  }
}
