@file:OptIn(ExperimentalJsExport::class)

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.models.Like
import ai.tambo.foundation.ngoma.models.Post
import ai.tambo.foundation.ngoma.models.PostComment
import ai.tambo.foundation.ngoma.models.Session
import ai.tambo.foundation.ngoma.models.User
import ai.tambo.tmodeler.ms.ext.create
import ai.tambo.tmodeler.ms.ext.delete
import ai.tambo.tmodeler.ms.ext.filter
import ai.tambo.tmodeler.ms.ext.lazy
import ai.tambo.tmodeler.ms.ext.update
import ai.tambo.tmodeler.scheduler.TGate
import kotlinx.datetime.Clock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.js.JsName

object PostCore {
    private fun rawKey(rawAny: Any?): String {
        val raw = rawAny?.toString()?.trim().orEmpty()
        if (raw.isEmpty() || raw == "{}" || raw == "null") return ""
        return raw
    }

    private fun numericId(rawAny: Any?): String {
        val raw = rawKey(rawAny)
        if (raw.isEmpty()) return ""
        return Regex("""\d+""").find(raw)?.value ?: raw
    }

    private fun postIdStr(post: Post): String {
        val idNum = numericId(post.id)
        if (idNum.isNotEmpty() && idNum != "0") return idNum
        val tNum = numericId(post.time_)
        return if (tNum.isNotEmpty()) tNum else "0"
    }

    private fun commentIdStr(comment: PostComment): String {
        val idNum = numericId(comment.id)
        if (idNum.isNotEmpty() && idNum != "0") return idNum
        val tNum = numericId(comment.time_)
        return if (tNum.isNotEmpty()) tNum else "0"
    }

    private fun commentPostIdStr(comment: PostComment): String {
        val explicit = numericId(comment.postKey_)
        if (explicit.isNotEmpty() && explicit != "0") return explicit
        val refVal = comment.post.getValue()
        if (refVal is Post) return postIdStr(refVal)
        val fromRef = numericId(refVal)
        if (fromRef.isNotEmpty() && fromRef != "0") {
            val matched = allPosts().firstOrNull { postIdStr(it) == fromRef || matchesKey(it.id, fromRef) }
            if (matched != null) return postIdStr(matched)
        }
        return ""
    }

    private fun commentParentIdStr(comment: PostComment): String {
        val explicit = numericId(comment.parentKey_)
        if (explicit.isNotEmpty() && explicit != "0") return explicit
        val refVal = comment.parent.getValue()
        if (refVal is PostComment) return commentIdStr(refVal)
        val fromRef = numericId(refVal)
        if (fromRef.isNotEmpty() && fromRef != "0") return fromRef
        return ""
    }

    private fun matchesKey(candidateAny: Any?, targetAny: Any?): Boolean {
        val cRaw = rawKey(candidateAny)
        val tRaw = rawKey(targetAny)
        if (cRaw.isEmpty() || tRaw.isEmpty()) return false
        if (cRaw == tRaw) return true
        val cNum = numericId(cRaw)
        val tNum = numericId(tRaw)
        return cNum.isNotEmpty() && cNum == tNum
    }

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

    private fun findUserById(userId: String): User? {
        val clean = rawKey(userId)
        val users = allUsers()
        if (clean.isNotEmpty()) {
            val matched = users.firstOrNull { u ->
                matchesKey(u.id, clean) || u.identifier_.trim().equals(clean, ignoreCase = true)
            }
            if (matched != null) return matched
        }
        val sessionUser = allSessions().lastOrNull()?.user?.getValue() as? User
        if (sessionUser != null) return sessionUser
        return users.lastOrNull()
    }

    private fun findPostById(postId: String): Post? {
        val clean = numericId(postId).ifEmpty { rawKey(postId) }
        val posts = allPosts()
        if (clean.isEmpty()) return posts.firstOrNull()
        return posts.firstOrNull { p ->
            val pid = postIdStr(p)
            pid == clean || matchesKey(p.id, clean) || p.time_.trim() == clean
        }
    }

    private fun findCommentById(commentId: String): PostComment? {
        val clean = numericId(commentId).ifEmpty { rawKey(commentId) }
        if (clean.isEmpty()) return null
        return allComments().firstOrNull { c ->
            val cid = commentIdStr(c)
            cid == clean || matchesKey(c.id, clean) || c.time_.trim() == clean
        }
    }

    private fun resolveUserId(ref: Any?): String {
        if (ref is User) return numericId(ref.id)
        return numericId(ref)
    }

    private fun postLikeUserIds(post: Post): List<Long> {
        val pid = postIdStr(post)
        return allLikes().filter { l ->
            val typeOk = l.targetType_.trim().ifEmpty { "post" } == "post"
            val lTarget = numericId(l.targetId_).ifEmpty {
                val pVal = l.post.getValue()
                if (pVal is Post) postIdStr(pVal) else numericId(pVal)
            }
            typeOk && lTarget == pid
        }.mapNotNull { l -> resolveUserId(l.user.getValue()).toLongOrNull() }.distinct()
    }

    private fun commentLikeUserIds(comment: PostComment): List<Long> {
        val cid = commentIdStr(comment)
        return allLikes().filter { l ->
            l.targetType_.trim() == "comment" && numericId(l.targetId_) == cid
        }.mapNotNull { l -> resolveUserId(l.user.getValue()).toLongOrNull() }.distinct()
    }

    private fun postJson(post: Post): String {
        val idStr = postIdStr(post)
        val authorIdStr = resolveUserId(post.author.getValue())
        val likeIds = postLikeUserIds(post)

        val map = mutableMapOf<String, JsonElement>(
            "id" to JsonPrimitive(idStr.toDoubleOrNull() ?: 0.0),
            "authorId" to JsonPrimitive(authorIdStr.toDoubleOrNull() ?: 0.0),
            "caption" to JsonPrimitive(post.caption_),
            "mediaUrl" to JsonPrimitive(post.mediaUrl_),
            "time" to JsonPrimitive(post.time_.toDoubleOrNull() ?: 0.0),
            "edited" to JsonPrimitive(post.edited_),
            "likes" to JsonArray(likeIds.map { JsonPrimitive(it.toDouble()) }),
        )
        if (post.mediaType_.isNotBlank()) {
            map["mediaType"] = JsonPrimitive(post.mediaType_)
        }
        return JsonObject(map).toString()
    }

    private fun commentJson(comment: PostComment, forcedPostId: String = ""): String {
        val idStr = commentIdStr(comment)
        val resolvedPost = commentPostIdStr(comment)
        val postIdStr = if (resolvedPost.isNotEmpty()) {
            resolvedPost
        } else if (forcedPostId.isNotEmpty()) {
            numericId(forcedPostId)
        } else {
            "0"
        }
        val authorIdStr = resolveUserId(comment.author.getValue())
        val parentIdStr = commentParentIdStr(comment)
        val likeIds = commentLikeUserIds(comment)

        val map = mutableMapOf<String, JsonElement>(
            "id" to JsonPrimitive(idStr.toDoubleOrNull() ?: 0.0),
            "postId" to JsonPrimitive(postIdStr.toDoubleOrNull() ?: 0.0),
            "authorId" to JsonPrimitive(authorIdStr.toDoubleOrNull() ?: 0.0),
            "text" to JsonPrimitive(comment.text_),
            "time" to JsonPrimitive(comment.time_.toDoubleOrNull() ?: 0.0),
            "edited" to JsonPrimitive(comment.edited_),
            "deleted" to JsonPrimitive(comment.deleted_),
            "likes" to JsonArray(likeIds.map { JsonPrimitive(it.toDouble()) }),
        )
        if (parentIdStr.isNotEmpty() && parentIdStr != "0") {
            map["parentId"] = JsonPrimitive(parentIdStr.toDoubleOrNull() ?: 0.0)
        }
        return JsonObject(map).toString()
    }

    fun posts(): String {
        val sorted = allPosts().sortedByDescending { it.time_.toLongOrNull() ?: 0L }
        return JsonArray(sorted.map { JsonPrimitive(postJson(it)) }).toString()
    }

    fun userPosts(userId: String): String {
        val target = numericId(userId)
        val filtered = allPosts()
            .filter { resolveUserId(it.author.getValue()) == target }
            .sortedByDescending { it.time_.toLongOrNull() ?: 0L }
        return JsonArray(filtered.map { JsonPrimitive(postJson(it)) }).toString()
    }

    fun createPost(
        actorUserId: String,
        caption: String,
        mediaUrl: String,
        mediaType: String,
        nowMs: Double,
    ): String {
        val cleanCaption = caption.trim()
        val cleanMediaUrl = mediaUrl.trim()
        if (cleanCaption.isEmpty() && cleanMediaUrl.isEmpty()) return ""

        val author = findUserById(actorUserId)
        val post = Post()
        if (author != null) {
            post.author.setValue(author)
        }
        post.caption_ = cleanCaption
        post.mediaUrl_ = cleanMediaUrl
        post.mediaType_ = if (cleanMediaUrl.isNotEmpty()) {
            mediaType.trim().ifEmpty { "image" }
        } else {
            ""
        }
        post.time_ = (if (nowMs > 0.0) nowMs.toLong() else Clock.System.now().toEpochMilliseconds()).toString()
        post.edited_ = false

        TGate.data {
            Post.tms.create(post)
        }
        return postJson(post)
    }

    fun attachPostMedia(actorUserId: String, postId: String, mediaUrl: String, mediaType: String): String {
        val post = findPostById(postId) ?: return ""
        val actorId = numericId(actorUserId)
        val authorId = resolveUserId(post.author.getValue())
        if (actorId.isNotEmpty() && authorId.isNotEmpty() && authorId != actorId) return ""

        post.mediaUrl_ = mediaUrl.trim()
        post.mediaType_ = if (post.mediaUrl_.isNotEmpty()) {
            mediaType.trim().ifEmpty { "image" }
        } else {
            ""
        }
        TGate.data {
            Post.tms.update(post)
        }
        return postJson(post)
    }

    fun updatePost(actorUserId: String, postId: String, caption: String): String {
        val post = findPostById(postId) ?: return ""
        val actorId = numericId(actorUserId)
        val authorId = resolveUserId(post.author.getValue())
        if (actorId.isNotEmpty() && authorId.isNotEmpty() && authorId != actorId) return ""

        val nextCaption = caption.trim()
        if (nextCaption.isEmpty() && post.mediaUrl_.isBlank()) return ""

        post.caption_ = nextCaption
        post.edited_ = true
        TGate.data {
            Post.tms.update(post)
        }
        return postJson(post)
    }

    fun deletePost(actorUserId: String, postId: String): Boolean {
        val post = findPostById(postId) ?: return false
        val actorId = numericId(actorUserId)
        val authorId = resolveUserId(post.author.getValue())
        if (actorId.isNotEmpty() && authorId.isNotEmpty() && authorId != actorId) return false

        val pid = postIdStr(post)
        val relatedComments = allComments().filter { commentPostIdStr(it) == pid }
        val relatedCommentIds = relatedComments.map { commentIdStr(it) }.toSet()
        val relatedLikes = allLikes().filter { l ->
            val typeOk = l.targetType_.trim().ifEmpty { "post" } == "post"
            val lTarget = numericId(l.targetId_).ifEmpty {
                val pVal = l.post.getValue()
                if (pVal is Post) postIdStr(pVal) else numericId(pVal)
            }
            val commentMatch = l.targetType_.trim() == "comment" && numericId(l.targetId_) in relatedCommentIds
            (typeOk && lTarget == pid) || commentMatch
        }

        relatedLikes.forEach { l ->
            TGate.data {
                Like.tms.delete(l)
            }
        }
        relatedComments.forEach { c ->
            TGate.data {
                PostComment.tms.delete(c)
            }
        }
        TGate.data {
            Post.tms.delete(post)
        }
        return true
    }

    fun togglePostLike(actorUserId: String, postId: String): String {
        val post = findPostById(postId) ?: return ""
        val user = findUserById(actorUserId)
        val actorId = user?.let { numericId(it.id) }?.ifEmpty { numericId(actorUserId) } ?: numericId(actorUserId)
        val pid = postIdStr(post)

        val existing = allLikes().filter { l ->
            val typeOk = l.targetType_.trim().ifEmpty { "post" } == "post"
            val lTarget = numericId(l.targetId_).ifEmpty {
                val pVal = l.post.getValue()
                if (pVal is Post) postIdStr(pVal) else numericId(pVal)
            }
            typeOk && lTarget == pid && resolveUserId(l.user.getValue()) == actorId
        }

        if (existing.isNotEmpty()) {
            existing.forEach { l ->
                TGate.data {
                    Like.tms.delete(l)
                }
            }
        } else {
            val like = Like()
            like.targetType_ = "post"
            like.targetId_ = pid
            if (user != null) {
                like.user.setValue(user)
            }
            like.post.setValue(post)
            TGate.data {
                Like.tms.create(like)
            }
        }
        return postJson(post)
    }

    fun comments(postId: String): String {
        val post = findPostById(postId)
        val pid = post?.let { postIdStr(it) } ?: numericId(postId)
        if (pid.isEmpty() || pid == "0") return "[]"
        val list = allComments()
            .filter { c -> commentPostIdStr(c) == pid }
            .sortedBy { it.time_.toLongOrNull() ?: 0L }
        return JsonArray(list.map { JsonPrimitive(commentJson(it, pid)) }).toString()
    }

    fun addComment(
        actorUserId: String,
        postId: String,
        text: String,
        parentCommentId: String,
        nowMs: Double,
    ): String {
        val post = findPostById(postId) ?: return ""
        val pid = postIdStr(post)
        if (pid.isEmpty() || pid == "0") return ""
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return ""

        val author = findUserById(actorUserId)
        val cleanParentInput = numericId(parentCommentId).ifEmpty { rawKey(parentCommentId) }
        val parent = if (cleanParentInput.isNotBlank() && cleanParentInput != "0") {
            findCommentById(cleanParentInput)
        } else {
            null
        }
        val resolvedParentId = parent?.let { commentIdStr(it) } ?: cleanParentInput

        val comment = PostComment()
        comment.post.setValue(post)
        comment.postKey_ = pid
        if (author != null) {
            comment.author.setValue(author)
        }
        comment.text_ = cleanText
        comment.time_ = (if (nowMs > 0.0) nowMs.toLong() else Clock.System.now().toEpochMilliseconds()).toString()
        comment.edited_ = false
        comment.deleted_ = false
        if (parent != null) {
            comment.parent.setValue(parent)
        }
        if (resolvedParentId.isNotEmpty() && resolvedParentId != "0") {
            comment.parentKey_ = resolvedParentId
        }

        TGate.data {
            PostComment.tms.create(comment)
        }
        return commentJson(comment, pid)
    }

    fun updateComment(actorUserId: String, commentId: String, text: String): String {
        val comment = findCommentById(commentId) ?: return ""
        val actorId = numericId(actorUserId)
        val authorId = resolveUserId(comment.author.getValue())
        if (comment.deleted_ || (actorId.isNotEmpty() && authorId.isNotEmpty() && authorId != actorId)) return ""

        val cleanText = text.trim()
        if (cleanText.isEmpty()) return ""

        comment.text_ = cleanText
        comment.edited_ = true
        TGate.data {
            PostComment.tms.update(comment)
        }
        return commentJson(comment)
    }

    fun deleteComment(actorUserId: String, commentId: String): Boolean {
        val comment = findCommentById(commentId) ?: return false
        val actorId = numericId(actorUserId)
        val authorId = resolveUserId(comment.author.getValue())
        if (actorId.isNotEmpty() && authorId.isNotEmpty() && authorId != actorId) return false

        val cid = commentIdStr(comment)
        val relatedLikes = allLikes().filter { l ->
            l.targetType_.trim() == "comment" && numericId(l.targetId_) == cid
        }
        relatedLikes.forEach { l ->
            TGate.data {
                Like.tms.delete(l)
            }
        }

        val hasReplies = allComments().any { r ->
            !r.deleted_ && commentParentIdStr(r) == cid
        }

        if (hasReplies) {
            comment.deleted_ = true
            comment.text_ = ""
            TGate.data {
                PostComment.tms.update(comment)
            }
        } else {
            TGate.data {
                PostComment.tms.delete(comment)
            }
        }
        return true
    }

    fun toggleCommentLike(actorUserId: String, commentId: String): String {
        val comment = findCommentById(commentId) ?: return ""
        val user = findUserById(actorUserId)
        val actorId = user?.let { numericId(it.id) }?.ifEmpty { numericId(actorUserId) } ?: numericId(actorUserId)
        val cid = commentIdStr(comment)

        val existing = allLikes().filter { l ->
            l.targetType_.trim() == "comment" &&
                numericId(l.targetId_) == cid &&
                resolveUserId(l.user.getValue()) == actorId
        }

        if (existing.isNotEmpty()) {
            existing.forEach { l ->
                TGate.data {
                    Like.tms.delete(l)
                }
            }
        } else {
            val like = Like()
            like.targetType_ = "comment"
            like.targetId_ = cid
            if (user != null) {
                like.user.setValue(user)
            }
            TGate.data {
                Like.tms.create(like)
            }
        }
        return commentJson(comment)
    }
}

@JsExport @JsName("ngomaPosts")
fun ngomaPosts(): String = PostCore.posts()

@JsExport @JsName("ngomaUserPosts")
fun ngomaUserPosts(userId: String): String = PostCore.userPosts(userId)

@JsExport @JsName("ngomaCreatePost")
fun ngomaCreatePost(actorUserId: String, caption: String, mediaUrl: String, mediaType: String, nowMs: Double): String =
    PostCore.createPost(actorUserId, caption, mediaUrl, mediaType, nowMs)

@JsExport @JsName("ngomaAttachPostMedia")
fun ngomaAttachPostMedia(actorUserId: String, postId: String, mediaUrl: String, mediaType: String): String =
    PostCore.attachPostMedia(actorUserId, postId, mediaUrl, mediaType)

@JsExport @JsName("ngomaUpdatePost")
fun ngomaUpdatePost(actorUserId: String, postId: String, caption: String): String =
    PostCore.updatePost(actorUserId, postId, caption)

@JsExport @JsName("ngomaDeletePost")
fun ngomaDeletePost(actorUserId: String, postId: String): Boolean =
    PostCore.deletePost(actorUserId, postId)

@JsExport @JsName("ngomaTogglePostLike")
fun ngomaTogglePostLike(actorUserId: String, postId: String): String =
    PostCore.togglePostLike(actorUserId, postId)

@JsExport @JsName("ngomaComments")
fun ngomaComments(postId: String): String =
    PostCore.comments(postId)

@JsExport @JsName("ngomaAddComment")
fun ngomaAddComment(actorUserId: String, postId: String, text: String, parentCommentId: String, nowMs: Double): String =
    PostCore.addComment(actorUserId, postId, text, parentCommentId, nowMs)

@JsExport @JsName("ngomaUpdateComment")
fun ngomaUpdateComment(actorUserId: String, commentId: String, text: String): String =
    PostCore.updateComment(actorUserId, commentId, text)

@JsExport @JsName("ngomaDeleteComment")
fun ngomaDeleteComment(actorUserId: String, commentId: String): Boolean =
    PostCore.deleteComment(actorUserId, commentId)

@JsExport @JsName("ngomaToggleCommentLike")
fun ngomaToggleCommentLike(actorUserId: String, commentId: String): String =
    PostCore.toggleCommentLike(actorUserId, commentId)
