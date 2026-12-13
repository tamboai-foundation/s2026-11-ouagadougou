@file:OptIn(ExperimentalJsExport::class)

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.models.Conversation
import ai.tambo.foundation.ngoma.models.Message
import ai.tambo.foundation.ngoma.models.MessageReaction
import ai.tambo.foundation.ngoma.models.Session
import ai.tambo.foundation.ngoma.models.User
import ai.tambo.tmodeler.model.TBaseModel
import ai.tambo.tmodeler.ms.ext.coreBuild
import ai.tambo.tmodeler.ms.ext.create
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

object MessagingCore {

    private fun allUsers(): List<User> =
        User.tms.with(User()).lazy().filter().coreBuild().toList()

    private fun allSessions(): List<Session> =
        Session.tms.with(Session()).lazy().filter().coreBuild().toList()

    private fun allConversations(): List<Conversation> =
        Conversation.tms.with(Conversation()).lazy().filter().coreBuild().toList()

    private fun allMessages(): List<Message> =
        Message.tms.with(Message()).lazy().filter().coreBuild().toList()

    private fun allReactions(): List<MessageReaction> =
        MessageReaction.tms.with(MessageReaction()).lazy().filter().coreBuild().toList()

    private fun modelId(model: TBaseModel): Long =
        if (model.isServed()) model.id_.toLong()
        else model._id_.toLong()

    private fun publicUserId(user: User): Long {
        val raw = user.id.toString().trim()
        if (raw.isEmpty() || raw == "{}") return 0L
        return Regex("""\d+""").find(raw)?.value?.toLongOrNull() ?: 0L
    }

    private fun relationKey(value: Any?): Long? =
        when (value) {
            is TBaseModel -> value.sKey
            else -> value?.toString()?.let { raw ->
                raw.toLongOrNull() ?: Regex("""\d+""").find(raw)?.value?.toLongOrNull()
            }
        }

    private fun currentUser(): User? {
        val session = allSessions().lastOrNull() ?: return null
        val relation = session.user.getValue()

        if (relation is User) return relation

        val key = relationKey(relation) ?: return null
        return allUsers().firstOrNull { it.sKey == key || publicUserId(it) == key || modelId(it) == key }
    }

    private fun matchesUser(user: User, candidateKey: Long?): Boolean {
        if (candidateKey == null || candidateKey == 0L) return false
        return user.sKey == candidateKey || publicUserId(user) == candidateKey || modelId(user) == candidateKey
    }

    private fun canAccess(conversation: Conversation, user: User): Boolean =
        user.sKey in conversation.participants.ids

    private fun accessibleConversation(id: Double, user: User): Conversation? =
        allConversations().firstOrNull {
            modelId(it) == id.toLong() && canAccess(it, user)
        }

    private fun findMessageById(messageId: Double): Message? {
        val target = messageId.toLong()
        return allMessages().firstOrNull { modelId(it) == target }
    }

    private fun conversationJson(conversation: Conversation, currentUser: User?, users: List<User>): JsonObject {
        val peer = users.firstOrNull { u ->
            u.sKey != currentUser?.sKey && u.sKey in conversation.participants.ids
        }
        val peerId = peer?.let { publicUserId(it).takeIf { id -> id > 0L } ?: modelId(it) } ?: 0L
        val peerName = peer?.name_?.takeIf { it.isNotBlank() } ?: ""

        return JsonObject(
            mapOf(
                "id" to JsonPrimitive(modelId(conversation)),
                "title" to JsonPrimitive(conversation.title_),
                "peerId" to JsonPrimitive(peerId),
                "peerName" to JsonPrimitive(peerName),
                "unread" to JsonPrimitive(conversation.unread_),
                "pinned" to JsonPrimitive(conversation.pinned_),
                "muted" to JsonPrimitive(conversation.muted_),
                "archived" to JsonPrimitive(conversation.archived_)
            )
        )
    }

    private fun messageJson(
        message: Message,
        conversations: List<Conversation>,
        users: List<User>,
        messages: List<Message>,
        reactions: List<MessageReaction>
    ): JsonObject {
        val conversationKey = relationKey(message.conversation.getValue())
        val authorKey = relationKey(message.author.getValue())
        val replyKey = relationKey(message.replyTo.getValue())

        val conversationId = conversations
            .firstOrNull { it.sKey == conversationKey }
            ?.let { modelId(it) } ?: 0L

        val authorId = users
            .firstOrNull { matchesUser(it, authorKey) }
            ?.let { publicUserId(it).takeIf { id -> id > 0L } ?: modelId(it) } ?: 0L

        val replyToId = messages
            .firstOrNull { it.sKey == replyKey }
            ?.let { modelId(it) } ?: 0L

        val reactionCounts = reactions
            .filter {
                relationKey(it.message.getValue()) == message.sKey &&
                        it.emoji_.isNotBlank()
            }
            .groupBy { it.emoji_ }
            .mapValues { (_, items) -> JsonPrimitive(items.size) }

        return JsonObject(
            mapOf(
                "id" to JsonPrimitive(modelId(message)),
                "conversationId" to JsonPrimitive(conversationId),
                "authorId" to JsonPrimitive(authorId),
                "text" to JsonPrimitive(message.text_),
                "time" to JsonPrimitive(message.time_.toDoubleOrNull() ?: 0.0),
                "replyToId" to JsonPrimitive(replyToId),
                "edited" to JsonPrimitive(message.edited_),
                "deleted" to JsonPrimitive(message.deleted_),
                "attachment" to JsonPrimitive(message.attachment_),
                "reactions" to JsonObject(reactionCounts)
            )
        )
    }

    fun conversations(): String {
        val user = currentUser() ?: return "[]"
        val users = allUsers()

        return JsonArray(
            allConversations()
                .filter { canAccess(it, user) }
                .map { conversationJson(it, user, users) }
        ).toString()
    }

    fun messages(conversationId: Double): String {
        val user = currentUser() ?: return "[]"
        val conversations = allConversations()
        val conversation = conversations.firstOrNull {
            modelId(it) == conversationId.toLong() && canAccess(it, user)
        } ?: return "[]"

        val messages = allMessages()
        val users = allUsers()
        val reactions = allReactions()

        val result = messages
            .filter {
                relationKey(it.conversation.getValue()) == conversation.sKey
            }
            .sortedBy {
                it.time_.toDoubleOrNull() ?: 0.0
            }
            .map {
                messageJson(it, conversations, users, messages, reactions)
            }

        return JsonArray(result).toString()
    }

    fun send(
        conversationId: Double,
        text: String,
        replyToId: Double,
        attachment: String
    ): Double {
        val user = currentUser() ?: return 0.0
        val conversation = accessibleConversation(conversationId, user) ?: return 0.0

        val message = Message()
        message.conversation.setValue(conversation)
        message.author.setValue(user)
        message.text_ = text
        message.time_ = Clock.System.now().toEpochMilliseconds().toString()
        message.attachment_ = attachment

        if (replyToId > 0) {
            val parent = allMessages().firstOrNull {
                modelId(it) == replyToId.toLong() &&
                        relationKey(it.conversation.getValue()) == conversation.sKey
            }
            if (parent != null) message.replyTo.setValue(parent)
        }

        TGate.data {
            Message.tms.create(message)
        }
        return modelId(message).toDouble()
    }

    fun edit(messageId: Double, text: String): Boolean {
        val user = currentUser() ?: return false
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return false

        val message = findMessageById(messageId) ?: return false
        if (message.deleted_) return false

        val authorKey = relationKey(message.author.getValue())
        if (authorKey != null && authorKey != 0L && !matchesUser(user, authorKey)) {
            return false
        }

        val convKey = relationKey(message.conversation.getValue()) ?: return false
        allConversations().firstOrNull {
            it.sKey == convKey && canAccess(it, user)
        } ?: return false

        message.text_ = cleanText
        message.edited_ = true
        TGate.data {
            Message.tms.update(message)
        }
        return true
    }

    fun remove(messageId: Double): Boolean {
        val user = currentUser() ?: return false
        val message = findMessageById(messageId) ?: return false

        val authorKey = relationKey(message.author.getValue())
        if (authorKey != null && authorKey != 0L && !matchesUser(user, authorKey)) {
            return false
        }

        val convKey = relationKey(message.conversation.getValue()) ?: return false
        allConversations().firstOrNull {
            it.sKey == convKey && canAccess(it, user)
        } ?: return false

        message.text_ = ""
        message.deleted_ = true
        TGate.data {
            Message.tms.update(message)
        }
        return true
    }

    fun react(messageId: Double, emoji: String): Boolean {
        val user = currentUser() ?: return false
        if (emoji.isBlank()) return false

        val message = findMessageById(messageId) ?: return false
        val convKey = relationKey(message.conversation.getValue()) ?: return false
        allConversations().firstOrNull {
            it.sKey == convKey && canAccess(it, user)
        } ?: return false

        if (message.deleted_) return false

        val existing = allReactions().firstOrNull {
            relationKey(it.message.getValue()) == message.sKey &&
                    relationKey(it.user.getValue()) == user.sKey &&
                    it.emoji_ == emoji
        }

        if (existing != null) {
            existing.emoji_ = ""
            TGate.data {
                MessageReaction.tms.update(existing)
            }
        } else {
            val reaction = MessageReaction()
            reaction.message.setValue(message)
            reaction.user.setValue(user)
            reaction.emoji_ = emoji
            TGate.data {
                MessageReaction.tms.create(reaction)
            }
        }

        return true
    }

    fun markRead(conversationId: Double): Boolean {
        val user = currentUser() ?: return false
        val conversation = accessibleConversation(conversationId, user) ?: return false

        conversation.unread_ = 0
        TGate.data {
            Conversation.tms.update(conversation)
        }
        return true
    }

    fun setPinned(conversationId: Double, value: Boolean): Boolean {
        val user = currentUser() ?: return false
        val conversation = accessibleConversation(conversationId, user) ?: return false

        conversation.pinned_ = value
        TGate.data {
            Conversation.tms.update(conversation)
        }
        return true
    }

    fun setMuted(conversationId: Double, value: Boolean): Boolean {
        val user = currentUser() ?: return false
        val conversation = accessibleConversation(conversationId, user) ?: return false

        conversation.muted_ = value
        TGate.data {
            Conversation.tms.update(conversation)
        }
        return true
    }

    fun setArchived(conversationId: Double, value: Boolean): Boolean {
        val user = currentUser() ?: return false
        val conversation = accessibleConversation(conversationId, user) ?: return false

        conversation.archived_ = value
        TGate.data {
            Conversation.tms.update(conversation)
        }
        return true
    }

    fun createConversation(title: String, targetUserId: Double): Double {
        val user = currentUser() ?: return 0.0
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return 0.0

        val targetId = targetUserId.toLong()
        if (targetId <= 0L) return 0.0

        val targetUser = allUsers().firstOrNull {
            matchesUser(it, targetId) && it.sKey != user.sKey
        } ?: return 0.0

        val conversation = Conversation()
        conversation.title_ = cleanTitle
        conversation.participants.setValue(listOf(user, targetUser))
        conversation.unread_ = 0
        conversation.pinned_ = false
        conversation.muted_ = false
        conversation.archived_ = false

        TGate.data {
            Conversation.tms.create(conversation)
        }
        return modelId(conversation).toDouble()
    }
}

@JsExport
@JsName("ngomaConversations")
fun ngomaConversations(): String = MessagingCore.conversations()

@JsExport
@JsName("ngomaMessages")
fun ngomaMessages(conversationId: Double): String =
    MessagingCore.messages(conversationId)

@JsExport
@JsName("ngomaSendMessage")
fun ngomaSendMessage(
    conversationId: Double,
    text: String,
    replyToId: Double,
    attachment: String
): Double = MessagingCore.send(conversationId, text, replyToId, attachment)

@JsExport
@JsName("ngomaEditMessage")
fun ngomaEditMessage(messageId: Double, text: String): Boolean =
    MessagingCore.edit(messageId, text)

@JsExport
@JsName("ngomaRemoveMessage")
fun ngomaRemoveMessage(messageId: Double): Boolean =
    MessagingCore.remove(messageId)

@JsExport
@JsName("ngomaReactMessage")
fun ngomaReactMessage(messageId: Double, emoji: String): Boolean =
    MessagingCore.react(messageId, emoji)

@JsExport
@JsName("ngomaMarkRead")
fun ngomaMarkRead(conversationId: Double): Boolean =
    MessagingCore.markRead(conversationId)

@JsExport
@JsName("ngomaSetPinned")
fun ngomaSetPinned(conversationId: Double, value: Boolean): Boolean =
    MessagingCore.setPinned(conversationId, value)

@JsExport
@JsName("ngomaSetMuted")
fun ngomaSetMuted(conversationId: Double, value: Boolean): Boolean =
    MessagingCore.setMuted(conversationId, value)

@JsExport
@JsName("ngomaSetArchived")
fun ngomaSetArchived(conversationId: Double, value: Boolean): Boolean =
    MessagingCore.setArchived(conversationId, value)

@JsExport
@JsName("ngomaCreateConversation")
fun ngomaCreateConversation(title: String, targetUserId: Double): Double =
    MessagingCore.createConversation(title, targetUserId)
