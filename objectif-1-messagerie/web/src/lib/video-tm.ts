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

export class VideoBridgeTM implements VideoBridge {
  private listeners = new Set<() => void>()

  constructor(private fallback: VideoBridge) {
    fallback.subscribe(() => this.emit())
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
    return tmPosts() ?? []
  }

  userPosts(userId: number): Post[] {
    if (!tmCore()) return this.fallback.userPosts(userId)
    return tmUserPosts(userId) ?? []
  }

  publish(input: { caption: string; file?: File }): Post {
    if (!tmCore()) return this.fallback.publish(input)

    if (input.file) {
      throw new Error(
        'Le stockage durable des images et vidéos n’est pas encore disponible. Publiez sans fichier pour le moment.',
      )
    }

    const id = tmPublishPost(input.caption)
    if (id === null || id <= 0) {
      throw new Error('La publication n’a pas pu être enregistrée.')
    }

    const post = this.posts().find((item) => item.id === id)
    if (!post) {
      throw new Error('La publication a été créée, mais elle est introuvable dans le core.')
    }

    this.emit()
    return post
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
