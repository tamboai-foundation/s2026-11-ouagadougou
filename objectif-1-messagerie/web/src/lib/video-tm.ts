import {
  tmCore,
  tmPosts,
  tmUserPosts,
  tmPostComments,
  tmPublishPost,
  tmEditPost,
  tmRemovePost,
  tmTogglePostLike,
  tmAddPostComment,
  tmEditPostComment,
  tmRemovePostComment,
  tmTogglePostCommentLike,
} from './tm'

import type { Post, PostComment, VideoBridge } from './types'
import { saveMedia, resolveMedia, onMediaLoaded } from './media'

export class VideoBridgeTM implements VideoBridge {
  private listeners = new Set<() => void>()

  constructor(private fallback: VideoBridge) {
    fallback.subscribe(() => this.emit())
    onMediaLoaded(() => this.emit())
  }

  private emit() {
    this.listeners.forEach((listener) => listener())
  }

  subscribe(listener: () => void) {
    this.listeners.add(listener)
    return () => this.listeners.delete(listener)
  }

   posts(): Post[] {
    if (!tmCore()) return this.fallback.posts()
    return (tmPosts() ?? []).map(withMedia)
  }

  userPosts(userId: number): Post[] {
    if (!tmCore()) return this.fallback.userPosts(userId)
    return (tmUserPosts(userId) ?? []).map(withMedia)
  }

  async publish(input: { caption: string; file?: File }): Promise<Post> {
    if (!tmCore()) return this.fallback.publish(input)

    let ref = ''
    let type = ''
    if (input.file) {
      ref = await saveMedia(input.file)
      type = input.file.type.startsWith('image/') ? 'image' : 'video'
    }

    const id = tmPublishPost(input.caption, ref, type)
    if (id === null) throw new Error('La publication n’a pas pu être enregistrée.')

    this.emit()
    return (
      this.posts().find((item) => item.id === id) ?? {
        id,
        authorId: 0,
        caption: input.caption,
        mediaUrl: '',
        time: Date.now(),
        likes: [],
      }
    )
  }

  editPost(postId: number, caption: string) {
    if (!tmCore()) return this.fallback.editPost(postId, caption)
    if (tmEditPost(postId, caption)) this.emit()
  }

  removePost(postId: number) {
    if (!tmCore()) return this.fallback.removePost(postId)
    if (tmRemovePost(postId)) this.emit()
  }

  toggleLike(postId: number) {
    if (!tmCore()) return this.fallback.toggleLike(postId)
    if (tmTogglePostLike(postId)) this.emit()
  }

  comments(postId: number): PostComment[] {
    if (!tmCore()) return this.fallback.comments(postId)
    return tmPostComments(postId) ?? []
  }

  addComment(postId: number, text: string, parentId?: number) {
    if (!tmCore()) return this.fallback.addComment(postId, text, parentId)
    const id = tmAddPostComment(postId, text, parentId ?? 0)
    if (id !== null && id > 0) this.emit()
  }

  editComment(commentId: number, text: string) {
    if (!tmCore()) return this.fallback.editComment(commentId, text)
    if (tmEditPostComment(commentId, text)) this.emit()
  }

  removeComment(commentId: number) {
    if (!tmCore()) return this.fallback.removeComment(commentId)
    if (tmRemovePostComment(commentId)) this.emit()
  }

  toggleCommentLike(commentId: number) {
    if (!tmCore()) return this.fallback.toggleCommentLike(commentId)
    if (tmTogglePostCommentLike(commentId)) this.emit()
  }
}

const withMedia = (p: Post): Post => ({ ...p, mediaUrl: resolveMedia(p.mediaUrl) })
