@file:OptIn(ExperimentalJsExport::class)

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.models.CommentLike
import ai.tambo.foundation.ngoma.models.Post
import ai.tambo.foundation.ngoma.models.PostComment
import ai.tambo.foundation.ngoma.models.PostLike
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

    private fun postLikePairKey(post: Post, user: User): String =
        "${modelId(post)}:${user.sKey}"

    private fun commentLikePairKey(comment: PostComment, user: User): String =
        "${modelId(comment)}:${user.sKey}"

    private fun allUsers(): List<User> =
        User.tms.with(User()).lazy().filter().coreBuild().toList()

    private fun allSessions(): List<Session> =
        Session.tms.with(Session()).lazy().filter().coreBuild().toList()

    private fun allPosts(): List<Post> =
        Post.tms.with(Post()).lazy().filter().coreBuild().toList()

    private fun allComments(): List<PostComment> =
        PostComment.tms.with(PostComment()).lazy().filter().coreBuild().toList()

    private fun allPostLikes(): List<PostLike> =
        PostLike.tms.with(PostLike()).lazy().filter().coreBuild().toList()

    private fun allCommentLikes(): List<CommentLike> =
        CommentLike.tms.with(CommentLike()).lazy().filter().coreBuild().toList()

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

    private fun postLikeUserIds(
        post: Post,
        likes: List<PostLike>,
        users: List<User>
    ): JsonArray {
        val userIds = likes
            .filter { relationKey(it.post.getValue()) == post.sKey }
            .mapNotNull { like ->
                val key = relationKey(like.user.getValue())
                users.firstOrNull { it.sKey == key }?.let { publicUserId(it) }
            }
            .distinct()

        return JsonArray(userIds.map { JsonPrimitive(it) })
    }

    private fun commentLikeUserIds(
        comment: PostComment,
        likes: List<CommentLike>,
        users: List<User>
    ): JsonArray {
        val userIds = likes
            .filter { relationKey(it.comment.getValue()) == comment.sKey }
            .mapNotNull { like ->
                val key = relationKey(like.user.getValue())
                users.firstOrNull { it.sKey == key }?.let { publicUserId(it) }
            }
            .distinct()

        return JsonArray(userIds.map { JsonPrimitive(it) })
    }

    private fun postJson(
        post: Post,
        likes: List<PostLike>,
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
            "time" to JsonPrimitive(timeFieldToMs(post.time_).toDouble()),
            "edited" to JsonPrimitive(post.edited_),
            "likes" to postLikeUserIds(post, likes, users)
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
        likes: List<CommentLike>,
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
            "time" to JsonPrimitive(timeFieldToMs(comment.time_).toDouble()),
            "edited" to JsonPrimitive(comment.edited_),
            "deleted" to JsonPrimitive(comment.deleted_),
            "likes" to commentLikeUserIds(comment, likes, users)
        )

        if (parentId > 0L) {
            fields["parentId"] = JsonPrimitive(parentId)
        }

        return JsonObject(fields)
    }

    fun posts(): String {
        if (currentUser() == null) return "[]"
        val posts = allPosts()
        val likes = allPostLikes()
        val users = allUsers()

        return JsonArray(
            posts.sortedByDescending { timeFieldToMs(it.time_) }
                .map { postJson(it, likes, users) }
        ).toString()
    }

    fun userPosts(userId: Double): String {
        if (currentUser() == null) return "[]"
        val posts = allPosts()
        val likes = allPostLikes()
        val users = allUsers()
        val targetId = userId.toLong()

        return JsonArray(
            posts.filter { post ->
                val authorKey = relationKey(post.author.getValue())
                users.firstOrNull { it.sKey == authorKey }?.let { publicUserId(it) } == targetId
            }.sortedByDescending { timeFieldToMs(it.time_) }
                .map { postJson(it, likes, users) }
        ).toString()
    }

    fun createPost(caption: String, mediaUrl: String, mediaType: String): Double {
        val user = currentUser() ?: return 0.0
        val post = Post()
        post.author.setValue(user)
        post.caption_ = caption.trim()
        post.mediaUrl_ = mediaUrl.trim()
        post.mediaType_ = mediaType.trim()
        post.time_ = msToLocalDateTime(Clock.System.now().toEpochMilliseconds())
        TGate.data {
            Post.tms.create(post)
        }
        return modelId(post).toDouble()
    }

    fun comments(postId: Double): String {
        if (currentUser() == null) return "[]"
        val posts = allPosts()
        val post = posts.firstOrNull { modelId(it) == postId.toLong() } ?: return "[]"
        val comments = allComments().filter { relationKey(it.post.getValue()) == post.sKey }
        val likes = allCommentLikes()
        val users = allUsers()

        return JsonArray(
            comments.sortedBy { timeFieldToMs(it.time_) }
                .map { commentJson(it, posts, comments, likes, users) }
        ).toString()
    }

    fun addComment(postId: Double, text: String, parentId: Double): Double {
        val user = currentUser() ?: return 0.0
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return 0.0

        val post = allPosts().firstOrNull { modelId(it) == postId.toLong() } ?: return 0.0
        val comment = PostComment()
        comment.post.setValue(post)
        comment.author.setValue(user)
        comment.text_ = cleanText
        comment.time_ = msToLocalDateTime(Clock.System.now().toEpochMilliseconds())

        if (parentId > 0) {
            val parent = allComments().firstOrNull { modelId(it) == parentId.toLong() }
            if (parent != null) comment.parent.setValue(parent)
        }

        TGate.data {
            PostComment.tms.create(comment)
        }
        return modelId(comment).toDouble()
    }

    fun togglePostLike(postId: Double): Boolean {
        val user = currentUser() ?: return false
        val post = allPosts().firstOrNull { modelId(it) == postId.toLong() } ?: return false
        val pair = postLikePairKey(post, user)

        val existing = allPostLikes().filter {
            it.pairKey_ == pair || (
                relationKey(it.post.getValue()) == post.sKey &&
                    relationKey(it.user.getValue()) == user.sKey
                )
        }

        if (existing.isNotEmpty()) {
            existing.forEach { like ->
                TGate.data { PostLike.tms.delete(like) }
            }
            return false
        }

        val like = PostLike()
        like.post.setValue(post)
        like.user.setValue(user)
        like.pairKey_ = pair
        TGate.data { PostLike.tms.create(like) }
        return true
    }

    fun toggleCommentLike(commentId: Double): Boolean {
        val user = currentUser() ?: return false
        val comment = allComments().firstOrNull { modelId(it) == commentId.toLong() } ?: return false
        val pair = commentLikePairKey(comment, user)

        val existing = allCommentLikes().filter {
            it.pairKey_ == pair || (
                relationKey(it.comment.getValue()) == comment.sKey &&
                    relationKey(it.user.getValue()) == user.sKey
                )
        }

        if (existing.isNotEmpty()) {
            existing.forEach { like ->
                TGate.data { CommentLike.tms.delete(like) }
            }
            return false
        }

        val like = CommentLike()
        like.comment.setValue(comment)
        like.user.setValue(user)
        like.pairKey_ = pair
        TGate.data { CommentLike.tms.create(like) }
        return true
    }
}

@JsExport @JsName("ngomaPosts")
fun ngomaPosts(): String = SocialCore.posts()

@JsExport @JsName("ngomaUserPosts")
fun ngomaUserPosts(userId: Double): String = SocialCore.userPosts(userId)

@JsExport @JsName("ngomaCreatePost")
fun ngomaCreatePost(caption: String, mediaUrl: String, mediaType: String): Double =
    SocialCore.createPost(caption, mediaUrl, mediaType)

@JsExport @JsName("ngomaComments")
fun ngomaComments(postId: Double): String = SocialCore.comments(postId)

@JsExport @JsName("ngomaAddComment")
fun ngomaAddComment(postId: Double, text: String, parentId: Double): Double =
    SocialCore.addComment(postId, text, parentId)

@JsExport @JsName("ngomaTogglePostLike")
fun ngomaTogglePostLike(postId: Double): Boolean = SocialCore.togglePostLike(postId)

@JsExport @JsName("ngomaToggleCommentLike")
fun ngomaToggleCommentLike(commentId: Double): Boolean = SocialCore.toggleCommentLike(commentId)
