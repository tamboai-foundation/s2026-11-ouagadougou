@file:OptIn(ExperimentalJsExport::class)

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.models.Like
import ai.tambo.foundation.ngoma.models.Post
import ai.tambo.foundation.ngoma.models.PostComment
import ai.tambo.foundation.ngoma.models.Session
import ai.tambo.foundation.ngoma.models.User
import ai.tambo.tmodeler.model.TBaseModel
import ai.tambo.tmodeler.ms.ext.coreBuild
import ai.tambo.tmodeler.ms.ext.create
import ai.tambo.tmodeler.ms.ext.delete
import ai.tambo.tmodeler.ms.ext.filter
import ai.tambo.tmodeler.ms.ext.lazy
import ai.tambo.tmodeler.ms.ext.update
import ai.tambo.tmodeler.scheduler.TGate
import kotlinx.datetime.Clock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.js.JsName

object SocialCore {

    private fun allUsers(): List<User> =
        User.tms.with(User()).lazy().filter().coreBuild().toList()

    private fun allSessions(): List<Session> =
        Session.tms.with(Session()).lazy().filter().coreBuild().toList()

    private fun allPosts(): List<Post> =
        Post.tms.with(Post()).lazy().filter().coreBuild().toList()

    private fun allComments(): List<PostComment> =
        PostComment.tms.with(PostComment()).lazy().filter().coreBuild().toList()

    private fun allLikes(): List<Like> =
        Like.tms.with(Like()).lazy().filter().coreBuild().toList()

    private fun modelId(model: TBaseModel): Long =
        if (model.isServed()) model.id_.toLong()
        else model._id_.toLong()

    private fun publicUserId(user: User): Long = kotlin.math.abs(user.sKey)

    private fun relationKey(value: Any?): Long? =
        when (value) {
            is TBaseModel -> value.sKey
            else -> value?.toString()?.toLongOrNull()
        }

    private fun currentUser(): User? {
        val session = allSessions().lastOrNull() ?: return null
        val relation = session.user.getValue()

        if (relation is User) return relation

        val key = relationKey(relation) ?: return null
        return allUsers().firstOrNull { it.sKey == key }
    }

    private fun likeUserIds(
        targetType: String,
        targetId: Long,
        likes: List<Like>,
        users: List<User>
    ): JsonArray {
        val userIds = likes
            .filter {
                it.targetType_ == targetType &&
                        it.targetId_ == targetId.toString()
            }
            .mapNotNull { like ->
                val key = relationKey(like.user.getValue())
                users.firstOrNull { it.sKey == key }?.let { publicUserId(it) }
            }
            .distinct()

        return JsonArray(userIds.map { JsonPrimitive(it) })
    }

    private fun postJson(
        post: Post,
        likes: List<Like>,
        users: List<User>
    ): JsonObject {
        val authorKey = relationKey(post.author.getValue())
        val authorId = users
            .firstOrNull { it.sKey == authorKey }
            ?.let { publicUserId(it) } ?: 0L

        val fields = mutableMapOf(
            "id" to JsonPrimitive(modelId(post)),
            "authorId" to JsonPrimitive(authorId),
            "caption" to JsonPrimitive(post.caption_),
            "mediaUrl" to JsonPrimitive(post.mediaUrl_),
            "time" to JsonPrimitive(post.time_.toDoubleOrNull() ?: 0.0),
            "edited" to JsonPrimitive(post.edited_),
            "likes" to likeUserIds("post", modelId(post), likes, users)
        )

        if (post.mediaType_ == "image" || post.mediaType_ == "video") {
            fields["mediaType"] = JsonPrimitive(post.mediaType_)
        }

        return JsonObject(fields)
    }

    private fun commentJson(
        comment: PostComment,
        posts: List<Post>,
        comments: List<PostComment>,
        likes: List<Like>,
        users: List<User>
    ): JsonObject {
        val postKey = relationKey(comment.post.getValue())
        val authorKey = relationKey(comment.author.getValue())
        val parentKey = relationKey(comment.parent.getValue())

        val postId = posts
            .firstOrNull { it.sKey == postKey }
            ?.let { modelId(it) } ?: 0L

        val authorId = users
            .firstOrNull { it.sKey == authorKey }
            ?.let { publicUserId(it) } ?: 0L

        val parentId = comments
            .firstOrNull { it.sKey == parentKey }
            ?.let { modelId(it) } ?: 0L

        val fields = mutableMapOf(
            "id" to JsonPrimitive(modelId(comment)),
            "postId" to JsonPrimitive(postId),
            "authorId" to JsonPrimitive(authorId),
            "text" to JsonPrimitive(comment.text_),
            "time" to JsonPrimitive(comment.time_.toDoubleOrNull() ?: 0.0),
            "edited" to JsonPrimitive(comment.edited_),
            "deleted" to JsonPrimitive(comment.deleted_),
            "likes" to likeUserIds("comment", modelId(comment), likes, users)
        )

        if (parentId > 0L) {
            fields["parentId"] = JsonPrimitive(parentId)
        }

        return JsonObject(fields)
    }

    fun posts(): String {
        if (currentUser() == null) return "[]"
        val posts = allPosts()
        val likes = allLikes()
        val users = allUsers()

        return JsonArray(
            posts.sortedByDescending {
                it.time_.toDoubleOrNull() ?: 0.0
            }.map {
                postJson(it, likes, users)
            }
        ).toString()
    }

    fun userPosts(userId: Double): String {
        if (currentUser() == null) return "[]"
        val posts = allPosts()
        val likes = allLikes()
        val users = allUsers()

        return JsonArray(
            posts.filter { post ->
                val authorKey = relationKey(post.author.getValue())
                users.firstOrNull { it.sKey == authorKey }
                    ?.let { publicUserId(it) } == userId.toLong()
            }.sortedByDescending {
                it.time_.toDoubleOrNull() ?: 0.0
            }.map {
                postJson(it, likes, users)
            }
        ).toString()
    }

    fun comments(postId: Double): String {
        if (currentUser() == null) return "[]"
        val post = allPosts().firstOrNull {
            modelId(it) == postId.toLong()
        } ?: return "[]"

        val comments = allComments()
        val likes = allLikes()
        val users = allUsers()
        val posts = listOf(post)

        return JsonArray(
            comments.filter {
                relationKey(it.post.getValue()) == post.sKey
            }.sortedBy {
                it.time_.toDoubleOrNull() ?: 0.0
            }.map {
                commentJson(it, posts, comments, likes, users)
            }
        ).toString()
    }

    fun publish(caption: String, mediaUrl: String, mediaType: String): Double {
        val user = currentUser() ?: return 0.0
        if (caption.isBlank() && mediaUrl.isBlank()) return 0.0

        val post = Post()
        post.author.setValue(user)
        post.caption_ = caption.trim()
        post.mediaUrl_ = mediaUrl
        post.mediaType_ = if (mediaType == "image" || mediaType == "video") mediaType else ""
        post.time_ = Clock.System.now().toEpochMilliseconds().toString()
        post.edited_ = false

        TGate.data {
            Post.tms.create(post)
        }
        return 1.0
    }

    fun editPost(postId: Double, caption: String): Boolean {
        val user = currentUser() ?: return false
        if (caption.isBlank()) return false

        val post = allPosts().firstOrNull {
            modelId(it) == postId.toLong()
        } ?: return false

        if (relationKey(post.author.getValue()) != user.sKey) return false

        post.caption_ = caption.trim()
        post.edited_ = true
        Post.tms.update(post)
        return true
    }

    fun removePost(postId: Double): Boolean {
        val user = currentUser() ?: return false
        val post = allPosts().firstOrNull {
            modelId(it) == postId.toLong()
        } ?: return false

        if (relationKey(post.author.getValue()) != user.sKey) return false

        val comments = allComments().filter {
            relationKey(it.post.getValue()) == post.sKey
        }
        val commentIds = comments.map { modelId(it).toString() }.toSet()

        allLikes()
            .filter {
                (it.targetType_ == "post" && it.targetId_ == modelId(post).toString()) ||
                        (it.targetType_ == "comment" && it.targetId_ in commentIds)
            }
            .forEach { TGate.data { Like.tms.delete(it) } }

        comments.forEach { TGate.data { PostComment.tms.delete(it) } }
        TGate.data { Post.tms.delete(post) }
        return true
    }

    fun toggleLike(postId: Double): Boolean {
        val user = currentUser() ?: return false
        val post = allPosts().firstOrNull {
            modelId(it) == postId.toLong()
        } ?: return false

        val targetId = modelId(post).toString()
        val existing = allLikes().firstOrNull {
            it.targetType_ == "post" &&
                    it.targetId_ == targetId &&
                    relationKey(it.user.getValue()) == user.sKey
        }

        if (existing != null) {
            TGate.data { Like.tms.delete(existing) }
        } else {
            val like = Like()
            like.targetType_ = "post"
            like.targetId_ = targetId
            like.user.setValue(user)
            like.post.setValue(post)
            Like.tms.create(like)
        }

        return true
    }

    fun addComment(postId: Double, text: String, parentId: Double): Double {
        val user = currentUser() ?: return 0.0
        if (text.isBlank()) return 0.0

        val post = allPosts().firstOrNull {
            modelId(it) == postId.toLong()
        } ?: return 0.0

        val parent = if (parentId > 0) {
            allComments().firstOrNull {
                modelId(it) == parentId.toLong() &&
                        relationKey(it.post.getValue()) == post.sKey &&
                        !it.deleted_
            } ?: return 0.0
        } else {
            null
        }

        val comment = PostComment()
        comment.post.setValue(post)
        comment.author.setValue(user)
        comment.text_ = text.trim()
        comment.time_ = Clock.System.now().toEpochMilliseconds().toString()
        comment.edited_ = false
        comment.deleted_ = false
        if (parent != null) comment.parent.setValue(parent)

        PostComment.tms.create(comment)
        return modelId(comment).toDouble()
    }

    fun editComment(commentId: Double, text: String): Boolean {
        val user = currentUser() ?: return false
        if (text.isBlank()) return false

        val comment = allComments().firstOrNull {
            modelId(it) == commentId.toLong()
        } ?: return false

        if (relationKey(comment.author.getValue()) != user.sKey) return false
        if (comment.deleted_) return false

        comment.text_ = text.trim()
        comment.edited_ = true
        PostComment.tms.update(comment)
        return true
    }

    fun removeComment(commentId: Double): Boolean {
        val user = currentUser() ?: return false

        val comment = allComments().firstOrNull {
            modelId(it) == commentId.toLong()
        } ?: return false

        if (relationKey(comment.author.getValue()) != user.sKey) return false
        if (comment.deleted_) return false

        comment.text_ = ""
        comment.deleted_ = true
        PostComment.tms.update(comment)
        return true
    }

    fun toggleCommentLike(commentId: Double): Boolean {
        val user = currentUser() ?: return false

        val comment = allComments().firstOrNull {
            modelId(it) == commentId.toLong()
        } ?: return false

        if (comment.deleted_) return false

        val post = allPosts().firstOrNull {
            it.sKey == relationKey(comment.post.getValue())
        } ?: return false

        val targetId = modelId(comment).toString()
        val existing = allLikes().firstOrNull {
            it.targetType_ == "comment" &&
                    it.targetId_ == targetId &&
                    relationKey(it.user.getValue()) == user.sKey
        }

        if (existing != null) {
            TGate.data { Like.tms.delete(existing) }
        } else {
            val like = Like()
            like.targetType_ = "comment"
            like.targetId_ = targetId
            like.user.setValue(user)
            like.post.setValue(post)
            Like.tms.create(like)
        }

        return true
    }
}


@JsExport
@JsName("ngomaPosts")
fun ngomaPosts(): String = SocialCore.posts()

@JsExport
@JsName("ngomaUserPosts")
fun ngomaUserPosts(userId: Double): String = SocialCore.userPosts(userId)

@JsExport
@JsName("ngomaPostComments")
fun ngomaPostComments(postId: Double): String = SocialCore.comments(postId)

@JsExport
@JsName("ngomaPublishPost")
fun ngomaPublishPost(caption: String, mediaUrl: String, mediaType: String): Double =
    SocialCore.publish(caption, mediaUrl, mediaType)

@JsExport
@JsName("ngomaEditPost")
fun ngomaEditPost(postId: Double, caption: String): Boolean =
    SocialCore.editPost(postId, caption)

@JsExport
@JsName("ngomaRemovePost")
fun ngomaRemovePost(postId: Double): Boolean =
    SocialCore.removePost(postId)

@JsExport
@JsName("ngomaTogglePostLike")
fun ngomaTogglePostLike(postId: Double): Boolean =
    SocialCore.toggleLike(postId)

@JsExport
@JsName("ngomaAddPostComment")
fun ngomaAddPostComment(postId: Double, text: String, parentId: Double): Double =
    SocialCore.addComment(postId, text, parentId)

@JsExport
@JsName("ngomaEditPostComment")
fun ngomaEditPostComment(commentId: Double, text: String): Boolean =
    SocialCore.editComment(commentId, text)

@JsExport
@JsName("ngomaRemovePostComment")
fun ngomaRemovePostComment(commentId: Double): Boolean =
    SocialCore.removeComment(commentId)

@JsExport
@JsName("ngomaTogglePostCommentLike")
fun ngomaTogglePostCommentLike(commentId: Double): Boolean =
    SocialCore.toggleCommentLike(commentId)
