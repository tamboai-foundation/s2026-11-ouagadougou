// Chargement du core Kotlin/Wasm (TModeler) : initialisation seulement + modèle d'exemple Note.
// Le core est construit par `npm run core:build` puis copié par `npm run sync:core` dans src/core.
// Sans lui, l'interface fonctionne quand même avec les mocks.
import { DB_NAME } from './config'
import type { Post, PostComment } from './types'

type NGomaCore = {
  ngomaInit(dbName: string): boolean
  ngomaCreateNote(title: string, content: string): number
  ngomaNoteCount(): number
  ngomaRegister(name: string, identifier: string, password: string, nowMs: number): string
  ngomaLogin(identifier: string, password: string): string
  ngomaRestoreSession(): string
  ngomaLogout(): void
  ngomaUsers(): string
  ngomaUpdateProfile(name: string, bio: string): string
  ngomaDeleteAccount(): void
  ngomaConversations(): string
  ngomaMessages(conversationId: number): string
  ngomaSendMessage(conversationId: number, text: string, replyToId: number, attachment: string): number
  ngomaEditMessage(messageId: number, text: string): boolean
  ngomaRemoveMessage(messageId: number): boolean
  ngomaReactMessage(messageId: number, emoji: string): boolean
  ngomaMarkRead(conversationId: number): boolean
  ngomaSetPinned(conversationId: number, value: boolean): boolean
  ngomaSetMuted(conversationId: number, value: boolean): boolean
  ngomaSetArchived(conversationId: number, value: boolean): boolean
  ngomaCreateConversation(title: string): number
  ngomaPosts(): string
  ngomaUserPosts(userId: number): string
  ngomaPostComments(postId: number): string
  ngomaPublishPost(caption: string): number
  ngomaEditPost(postId: number, caption: string): boolean
  ngomaRemovePost(postId: number): boolean
  ngomaTogglePostLike(postId: number): boolean
  ngomaAddPostComment(postId: number, text: string, parentId: number): number
  ngomaEditPostComment(commentId: number, text: string): boolean
  ngomaRemovePostComment(commentId: number): boolean
  ngomaTogglePostCommentLike(commentId: number): boolean
}

let core: NGomaCore | null = null

export async function startTModeler(): Promise<boolean> {
  try {
    // Présent seulement après npm run sync:core : sans lui, aucune erreur, l'interface reste sur les mocks
    const load = Object.values(import.meta.glob<{ default?: unknown }>('../core/ngoma-core-web-wasm-js.mjs'))[0]
    if (!load) return false
    const mod = await load()
    const c = (mod.default ?? mod) as NGomaCore
    if (!c.ngomaInit(DB_NAME)) return false
    core = c
    return true
  } catch {
    return false
  }
}

export function tmCore(): NGomaCore | null {
  return core
}

export function noteCount(): number | null {
  return core ? core.ngomaNoteCount() : null
}

export function createNote(title: string, content: string): boolean {
  if (!core) return false
  core.ngomaCreateNote(title, content)
  return true
}


export function tmConversations(): unknown[] | null {
  if (!core) return null

  try {
    return JSON.parse(core.ngomaConversations()) as unknown[]
  } catch {
    return null
  }
}

export function tmMessages(conversationId: number): unknown[] | null {
  if (!core) return null

  try {
    return JSON.parse(core.ngomaMessages(conversationId)) as unknown[]
  } catch {
    return null
  }
}


// CRUD du module Conversations et Messages.
export function tmSendMessage(conversationId: number, text: string, replyToId = 0, attachment = ''): number | null {
  if (!core) return null
  try { return core.ngomaSendMessage(conversationId, text, replyToId, attachment) } catch { return null }
}

export function tmEditMessage(messageId: number, text: string): boolean {
  if (!core) return false
  try { return core.ngomaEditMessage(messageId, text) } catch { return false }
}

export function tmRemoveMessage(messageId: number): boolean {
  if (!core) return false
  try { return core.ngomaRemoveMessage(messageId) } catch { return false }
}

export function tmReactMessage(messageId: number, emoji: string): boolean {
  if (!core) return false
  try { return core.ngomaReactMessage(messageId, emoji) } catch { return false }
}

export function tmMarkRead(conversationId: number): boolean {
  if (!core) return false
  try { return core.ngomaMarkRead(conversationId) } catch { return false }
}

export function tmSetPinned(conversationId: number, value: boolean): boolean {
  if (!core) return false
  try { return core.ngomaSetPinned(conversationId, value) } catch { return false }
}

export function tmSetMuted(conversationId: number, value: boolean): boolean {
  if (!core) return false
  try { return core.ngomaSetMuted(conversationId, value) } catch { return false }
}

export function tmSetArchived(conversationId: number, value: boolean): boolean {
  if (!core) return false
  try { return core.ngomaSetArchived(conversationId, value) } catch { return false }
}

export function tmCreateConversation(title: string): number | null {
  if (!core) return null
  try { return core.ngomaCreateConversation(title) } catch { return null }
}

// Identifiant public de l'utilisateur connecté dans TModeler.
export function tmCurrentUserId(): number | null {
  if (!core) return null
  try {
    const raw = core.ngomaRestoreSession()
    if (!raw) return null
    const user = JSON.parse(raw) as { id?: number }
    return typeof user.id === 'number' && user.id > 0 ? user.id : null
  } catch {
    return null
  }
}

// CRUD du module Publications et Interactions.
export function tmPosts(): Post[] | null {
  if (!core) return null
  try { return JSON.parse(core.ngomaPosts()) as Post[] } catch { return null }
}

export function tmUserPosts(userId: number): Post[] | null {
  if (!core) return null
  try { return JSON.parse(core.ngomaUserPosts(userId)) as Post[] } catch { return null }
}

export function tmPostComments(postId: number): PostComment[] | null {
  if (!core) return null
  try { return JSON.parse(core.ngomaPostComments(postId)) as PostComment[] } catch { return null }
}

export function tmPublishPost(caption: string): number | null {
  if (!core) return null
  try { return core.ngomaPublishPost(caption) } catch { return null }
}

export function tmEditPost(postId: number, caption: string): boolean {
  if (!core) return false
  try { return core.ngomaEditPost(postId, caption) } catch { return false }
}

export function tmRemovePost(postId: number): boolean {
  if (!core) return false
  try { return core.ngomaRemovePost(postId) } catch { return false }
}

export function tmTogglePostLike(postId: number): boolean {
  if (!core) return false
  try { return core.ngomaTogglePostLike(postId) } catch { return false }
}

export function tmAddPostComment(postId: number, text: string, parentId = 0): number | null {
  if (!core) return null
  try { return core.ngomaAddPostComment(postId, text, parentId) } catch { return null }
}

export function tmEditPostComment(commentId: number, text: string): boolean {
  if (!core) return false
  try { return core.ngomaEditPostComment(commentId, text) } catch { return false }
}

export function tmRemovePostComment(commentId: number): boolean {
  if (!core) return false
  try { return core.ngomaRemovePostComment(commentId) } catch { return false }
}

export function tmTogglePostCommentLike(commentId: number): boolean {
  if (!core) return false
  try { return core.ngomaTogglePostCommentLike(commentId) } catch { return false }
}
