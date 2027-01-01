@file:OptIn(ExperimentalJsExport::class)

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.models.Conversation
import ai.tambo.foundation.ngoma.models.ConversationMember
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

    private fun memberPairKey(conversation: Conversation, user: User): String =
        "${modelId(conversation)}:${user.sKey}"

    private fun allUsers(): List<User> =
        User.tms.with(User()).lazy().filter().coreBuild().toList()

    private fun allSessions(): List<Session> =
        Session.tms.with(Session()).lazy().filter().coreBuild().toList()

    private fun allConversations(): List<Conversation> =
        Conversation.tms.with(Conversation()).lazy().filter().coreBuild().toList()

    private fun allMembers(): List<ConversationMember> =
        ConversationMember.tms.with(ConversationMember()).lazy().filter().coreBuild().toList()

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

    private fun messageTimeMs(message: Message): Long = timeFieldToMs(message.time_)

    private fun lastReadAtMs(member: ConversationMember?): Long =
        timeFieldToMs(member?.lastReadAt_)

    private fun currentUser(): User? {
        val session = allSessions().lastOrNull() ?: return null
        val relation = session.user.getValue()

        if (relation is User) return relation

        val key = relationKey(relation) ?: return null
        return allUsers().firstOrNull { matchesUser(it, key) }
    }

    private fun matchesUser(user: User, candidateKey: Long?): Boolean {
        if (candidateKey == null || candidateKey == 0L) return false
        return user.sKey == candidateKey || publicUserId(user) == candidateKey || modelId(user) == candidateKey
    }

    private fun findMember(
        conversation: Conversation,
        user: User,
        members: List<ConversationMember> = allMembers()
    ): ConversationMember? {
        val expectedPair = memberPairKey(conversation, user)
        return members.firstOrNull { m ->
            m.pairKey_ == expectedPair || (
                relationKey(m.conversation.getValue()) == conversation.sKey &&
                    matchesUser(user, relationKey(m.user.getValue()))
                )
        }
    }

    private fun canAccess(
        conversation: Conversation,
        user: User,
        members: List<ConversationMember> = allMembers()
    ): Boolean = findMember(conversation, user, members) != null

    private fun accessibleConversation(id: Double, user: User): Conversation? {
        val members = allMembers()
        return allConversations().firstOrNull {
            modelId(it) == id.toLong() && canAccess(it, user, members)
        }
    }

    private fun findMessageById(messageId: Double): Message? {
        val target = messageId.toLong()
        return allMessages().firstOrNull { modelId(it) == target }
    }

    private fun computeUnreadCount(
        conversation: Conversation,
        user: User,
        messages: List<Message>,
        member: ConversationMember?
    ): Int {
        val readAt = lastReadAtMs(member)
        return messages.count { msg ->
            !msg.deleted_ &&
                relationKey(msg.conversation.getValue()) == conversation.sKey &&
                relationKey(msg.author.getValue())?.let { !matchesUser(user, it) } == true &&
                messageTimeMs(msg) > readAt
        }
    }

    private fun conversationJson(
        conversation: Conversation,
        currentUser: User?,
        users: List<User>,
        members: List<ConversationMember>,
        messages: List<Message>
    ): JsonObject {
        val convMemberKeys = members
            .filter { relationKey(it.conversation.getValue()) == conversation.sKey }
            .mapNotNull { relationKey(it.user.getValue()) }
            .toSet()

        val peer = users.firstOrNull { u ->
            u.sKey != currentUser?.sKey && (u.sKey in convMemberKeys || matchesUser(u, convMemberKeys.firstOrNull { k -> k != currentUser?.sKey }))
        }
        val peerId = peer?.let { publicUserId(it).takeIf { id -> id > 0L } ?: modelId(it) } ?: 0L
        val peerName = peer?.name_?.takeIf { it.isNotBlank() } ?: ""

        val member = currentUser?.let { findMember(conversation, it, members) }
        val unreadCount = if (currentUser != null) {
            computeUnreadCount(conversation, currentUser, messages, member)
        } else {
            0
        }

        return JsonObject(
            mapOf(
                "id" to JsonPrimitive(modelId(conversation)),
                "title" to JsonPrimitive(conversation.title_),
                "peerId" to JsonPrimitive(peerId),
                "peerName" to JsonPrimitive(peerName),
                "unread" to JsonPrimitive(unreadCount),
                "lastReadAt" to JsonPrimitive(lastReadAtMs(member).toDouble()),
                "pinned" to JsonPrimitive(member?.pinned_ ?: false),
                "muted" to JsonPrimitive(member?.muted_ ?: false),
                "archived" to JsonPrimitive(member?.archived_ ?: false)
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

        val uniqueReactions = reactions
            .filter {
                relationKey(it.message.getValue()) == message.sKey &&
                    it.emoji_.isNotBlank()
            }
            .distinctBy { reaction ->
                val rUserKey = relationKey(reaction.user.getValue()) ?: modelId(reaction)
                "$rUserKey:${reaction.emoji_}"
            }

        val reactionCounts = uniqueReactions
            .groupBy { it.emoji_ }
            .mapValues { (_, items) -> JsonPrimitive(items.size) }

        return JsonObject(
            mapOf(
                "id" to JsonPrimitive(modelId(message)),
                "conversationId" to JsonPrimitive(conversationId),
                "authorId" to JsonPrimitive(authorId),
                "text" to JsonPrimitive(message.text_),
                "time" to JsonPrimitive(messageTimeMs(message).toDouble()),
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
        val members = allMembers()
        val messages = allMessages()

        return JsonArray(
            allConversations()
                .filter { canAccess(it, user, members) }
                .map { conversationJson(it, user, users, members, messages) }
        ).toString()
    }

    fun messages(conversationId: Double): String {
        val user = currentUser() ?: return "[]"
        val conversations = allConversations()
        val members = allMembers()
        val conversation = conversations.firstOrNull {
            modelId(it) == conversationId.toLong() && canAccess(it, user, members)
        } ?: return "[]"

        val messages = allMessages()
        val users = allUsers()
        val reactions = allReactions()

        val result = messages
            .filter {
                relationKey(it.conversation.getValue()) == conversation.sKey
            }
            .sortedWith(
                compareBy<Message>({ messageTimeMs(it) }, { modelId(it) })
            )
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

        val nowMs = Clock.System.now().toEpochMilliseconds()
        val message = Message()
        message.conversation.setValue(conversation)
        message.author.setValue(user)
        message.text_ = text
        message.time_ = msToLocalDateTime(nowMs)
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

        val member = findMember(conversation, user)
        if (member != null) {
            val nextRead = maxOf(lastReadAtMs(member), nowMs)
            member.lastReadAt_ = msToLocalDateTime(nextRead)
            TGate.data {
                ConversationMember.tms.update(member)
            }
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
        if (authorKey == null || authorKey == 0L || !matchesUser(user, authorKey)) {
            return false
        }

        val convKey = relationKey(message.conversation.getValue()) ?: return false
        val members = allMembers()
        allConversations().firstOrNull {
            it.sKey == convKey && canAccess(it, user, members)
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
        if (authorKey == null || authorKey == 0L || !matchesUser(user, authorKey)) {
            return false
        }

        val convKey = relationKey(message.conversation.getValue()) ?: return false
        val members = allMembers()
        allConversations().firstOrNull {
            it.sKey == convKey && canAccess(it, user, members)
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
        val cleanEmoji = emoji.trim()
        if (cleanEmoji.isEmpty()) return false

        val message = findMessageById(messageId) ?: return false
        if (message.deleted_) return false

        val convKey = relationKey(message.conversation.getValue()) ?: return false
        val members = allMembers()
        allConversations().firstOrNull {
            it.sKey == convKey && canAccess(it, user, members)
        } ?: return false

        val matching = allReactions().filter {
            relationKey(it.message.getValue()) == message.sKey &&
                matchesUser(user, relationKey(it.user.getValue())) &&
                it.emoji_ == cleanEmoji
        }

        if (matching.isNotEmpty()) {
            matching.forEach { reaction ->
                reaction.emoji_ = ""
                TGate.data {
                    MessageReaction.tms.update(reaction)
                }
            }
        } else {
            val reaction = MessageReaction()
            reaction.message.setValue(message)
            reaction.user.setValue(user)
            reaction.emoji_ = cleanEmoji
            TGate.data {
                MessageReaction.tms.create(reaction)
            }
        }

        return true
    }

    fun markRead(conversationId: Double): Boolean {
        val user = currentUser() ?: return false
        val conversation = accessibleConversation(conversationId, user) ?: return false
        val member = findMember(conversation, user) ?: return false

        val nowMs = Clock.System.now().toEpochMilliseconds()
        member.lastReadAt_ = msToLocalDateTime(maxOf(lastReadAtMs(member), nowMs))
        TGate.data {
            ConversationMember.tms.update(member)
        }
        return true
    }

    fun setPinned(conversationId: Double, value: Boolean): Boolean {
        val user = currentUser() ?: return false
        val conversation = accessibleConversation(conversationId, user) ?: return false
        val member = findMember(conversation, user) ?: return false

        member.pinned_ = value
        TGate.data {
            ConversationMember.tms.update(member)
        }
        return true
    }

    fun setMuted(conversationId: Double, value: Boolean): Boolean {
        val user = currentUser() ?: return false
        val conversation = accessibleConversation(conversationId, user) ?: return false
        val member = findMember(conversation, user) ?: return false

        member.muted_ = value
        TGate.data {
            ConversationMember.tms.update(member)
        }
        return true
    }

    fun setArchived(conversationId: Double, value: Boolean): Boolean {
        val user = currentUser() ?: return false
        val conversation = accessibleConversation(conversationId, user) ?: return false
        val member = findMember(conversation, user) ?: return false

        member.archived_ = value
        TGate.data {
            ConversationMember.tms.update(member)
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
        TGate.data {
            Conversation.tms.create(conversation)
        }

        val nowMs = Clock.System.now().toEpochMilliseconds()
        listOf(user to nowMs, targetUser to 0L).forEach { (participant, initialReadAt) ->
            val member = ConversationMember()
            member.conversation.setValue(conversation)
            member.user.setValue(participant)
            member.pairKey_ = memberPairKey(conversation, participant)
            member.pinned_ = false
            member.muted_ = false
            member.archived_ = false
            member.lastReadAt_ = msToLocalDateTime(initialReadAt)
            TGate.data {
                ConversationMember.tms.create(member)
            }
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
