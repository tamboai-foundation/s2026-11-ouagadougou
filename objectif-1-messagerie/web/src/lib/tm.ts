import { DB_NAME } from './config'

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
  ngomaPosts(): string
  ngomaUserPosts(userId: string): string
  ngomaCreatePost(actorUserId: string, caption: string, mediaUrl: string, mediaType: string, nowMs: number): string
  ngomaAttachPostMedia(actorUserId: string, postId: string, mediaUrl: string, mediaType: string): string
  ngomaUpdatePost(actorUserId: string, postId: string, caption: string): string
  ngomaDeletePost(actorUserId: string, postId: string): boolean
  ngomaTogglePostLike(actorUserId: string, postId: string): string
  ngomaComments(postId: string): string
  ngomaAddComment(actorUserId: string, postId: string, text: string, parentCommentId: string, nowMs: number): string
  ngomaUpdateComment(actorUserId: string, commentId: string, text: string): string
  ngomaDeleteComment(actorUserId: string, commentId: string): boolean
  ngomaToggleCommentLike(actorUserId: string, commentId: string): string
}

let core: NGomaCore | null = null

export async function startTModeler(): Promise<boolean> {
  try {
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
