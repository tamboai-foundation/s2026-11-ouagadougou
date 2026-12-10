import { tmCore } from './tm'
import type { Post, PostComment, VideoBridge } from './types'

const parseList = <T>(raw: string): T[] => {
  if (!raw) return []
  return (JSON.parse(raw) as string[]).map((item) => JSON.parse(item) as T)
}

const parseItem = <T>(raw: string): T | null => (raw ? (JSON.parse(raw) as T) : null)

function detectMediaType(file: File): 'image' | 'video' {
  if (file.type.startsWith('video/')) return 'video'
  if (file.type.startsWith('image/')) return 'image'
  if (/\.(mp4|webm|mov|ogg|m4v)$/i.test(file.name)) return 'video'
  return 'image'
}

export class VideoBridgeTM implements VideoBridge {
  private listeners = new Set<() => void>()
  private postsCache: Post[] = []
  private commentsCache = new Map<number, PostComment[]>()
  private activeUserId: number | null = null

  constructor(private fallback: VideoBridge) {
    fallback.subscribe(() => this.emit())
  }

  setActiveUser(userId: number | null) {
    this.activeUserId = userId
    this.refreshAll()
    this.emit()
  }

  private resolveActorId(): number | null {
    if (this.activeUserId != null && this.activeUserId > 0) return this.activeUserId
    const c = tmCore()
    if (!c) return null
    const rawSession = c.ngomaRestoreSession()
    if (!rawSession) return null
    const sessionUser = JSON.parse(rawSession) as { id?: number }
    return sessionUser.id && sessionUser.id > 0 ? sessionUser.id : null
  }

  private emit() {
    this.listeners.forEach((l) => l())
  }

  private refreshAll() {
    const c = tmCore()
    if (!c) return
    this.postsCache = parseList<Post>(c.ngomaPosts())
    for (const p of this.postsCache) {
      this.commentsCache.set(p.id, parseList<PostComment>(c.ngomaComments(String(p.id))))
    }
  }

  private refreshPostComments(postId: number) {
    const c = tmCore()
    if (!c) return
    this.commentsCache.set(postId, parseList<PostComment>(c.ngomaComments(String(postId))))
  }

  subscribe(listener: () => void) {
    this.listeners.add(listener)
    return () => this.listeners.delete(listener)
  }

  posts(): Post[] {
    const c = tmCore()
    if (!c) return this.fallback.posts()
    this.postsCache = parseList<Post>(c.ngomaPosts())
    return this.postsCache
  }

  userPosts(userId: number): Post[] {
    const c = tmCore()
    if (!c) return this.fallback.userPosts(userId)
    return parseList<Post>(c.ngomaUserPosts(String(userId)))
  }

  publish(input: { caption: string; file?: File; authorId?: number }): Post {
    const c = tmCore()
    if (!c) return this.fallback.publish(input)
    const actorId = input.authorId ?? this.resolveActorId() ?? 0
    const now = Date.now()
    const mediaType = input.file ? detectMediaType(input.file) : ''
    const mediaUrl = input.file ? URL.createObjectURL(input.file) : ''

    const rawCreated = c.ngomaCreatePost(String(actorId), input.caption, mediaUrl, mediaType, now)
    const created = parseItem<Post>(rawCreated)
    if (!created) throw new Error('Création de la publication refusée')

    if (mediaUrl) {
      c.ngomaAttachPostMedia(String(actorId), String(created.id), mediaUrl, mediaType)
    }

    this.refreshAll()
    this.emit()
    return {
      ...created,
      mediaUrl: mediaUrl || created.mediaUrl,
      mediaType: (mediaType || created.mediaType) as 'image' | 'video' | undefined,
    }
  }

  editPost(postId: number, caption: string, actorUserId?: number): void {
    const c = tmCore()
    if (!c) return this.fallback.editPost(postId, caption)
    const actorId = actorUserId ?? this.resolveActorId() ?? 0
    const updated = parseItem<Post>(c.ngomaUpdatePost(String(actorId), String(postId), caption))
    if (updated) {
      this.refreshAll()
      this.emit()
    }
  }

  removePost(postId: number, actorUserId?: number): void {
    const c = tmCore()
    if (!c) return this.fallback.removePost(postId)
    const actorId = actorUserId ?? this.resolveActorId() ?? 0
    const deleted = c.ngomaDeletePost(String(actorId), String(postId))
    if (deleted) {
      this.commentsCache.delete(postId)
      this.refreshAll()
      this.emit()
    }
  }

  toggleLike(postId: number, actorUserId?: number): void {
    const c = tmCore()
    if (!c) return this.fallback.toggleLike(postId)
    const actorId = actorUserId ?? this.resolveActorId() ?? 0
    const updated = parseItem<Post>(c.ngomaTogglePostLike(String(actorId), String(postId)))
    if (updated) {
      this.refreshAll()
      this.emit()
    }
  }

  comments(postId: number): PostComment[] {
    const c = tmCore()
    if (!c) return this.fallback.comments(postId)
    const list = parseList<PostComment>(c.ngomaComments(String(postId)))
    this.commentsCache.set(postId, list)
    return list
  }

  addComment(postId: number, text: string, parentId?: number, actorUserId?: number): void {
    const c = tmCore()
    if (!c) return this.fallback.addComment(postId, text, parentId)
    const actorId = actorUserId ?? this.resolveActorId() ?? 0
    const created = parseItem<PostComment>(
      c.ngomaAddComment(
        String(actorId),
        String(postId),
        text,
        parentId != null ? String(parentId) : '',
        Date.now(),
      ),
    )
    if (created) {
      this.refreshPostComments(postId)
      this.emit()
    }
  }

  editComment(commentId: number, text: string, actorUserId?: number): void {
    const c = tmCore()
    if (!c) return this.fallback.editComment(commentId, text)
    const actorId = actorUserId ?? this.resolveActorId() ?? 0
    const updated = parseItem<PostComment>(
      c.ngomaUpdateComment(String(actorId), String(commentId), text),
    )
    if (updated) {
      this.refreshPostComments(updated.postId)
      this.emit()
    }
  }

  removeComment(commentId: number, actorUserId?: number): void {
    const c = tmCore()
    if (!c) return this.fallback.removeComment(commentId)
    const actorId = actorUserId ?? this.resolveActorId() ?? 0
    const target = [...this.commentsCache.values()].flat().find((item) => item.id === commentId)
    const ok = c.ngomaDeleteComment(String(actorId), String(commentId))
    if (ok) {
      if (target) this.refreshPostComments(target.postId)
      else this.refreshAll()
      this.emit()
    }
  }

  toggleCommentLike(commentId: number, actorUserId?: number): void {
    const c = tmCore()
    if (!c) return this.fallback.toggleCommentLike(commentId)
    const actorId = actorUserId ?? this.resolveActorId() ?? 0
    const updated = parseItem<PostComment>(
      c.ngomaToggleCommentLike(String(actorId), String(commentId)),
    )
    if (updated) {
      this.refreshPostComments(updated.postId)
      this.emit()
    }
  }
}
