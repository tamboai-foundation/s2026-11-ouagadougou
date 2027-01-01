@file:OptIn(ExperimentalJsExport::class)

package ai.tambo.foundation.ngoma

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

object AccountCore {
    private fun allUsers(): List<User> = User.tms.with(User()).lazy().filter().coreBuild().toList()
    private fun allSessions(): List<Session> = Session.tms.with(Session()).lazy().filter().coreBuild().toList()

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    private fun idString(u: User): String {
        val raw = u.sKey.toString().trim()
        if (raw.isEmpty() || raw == "{}") return ""
        return Regex("""\d+""").find(raw)?.value ?: ""
    }

    private fun json(u: User) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(idString(u).toDoubleOrNull() ?: 0.0),
            "name" to JsonPrimitive(u.name_),
            "bio" to JsonPrimitive(u.bio_),
            "joinedAt" to JsonPrimitive(timeFieldToMs(u.joinedAt_).toDouble()),
            "status" to JsonPrimitive(u.status_),
        )
    ).toString()

    private fun relationKey(value: Any?): Long? =
        when (value) {
            is TBaseModel -> value.sKey
            else -> value?.toString()?.toLongOrNull()
        }

    private fun current(): User? {
        val session = allSessions().lastOrNull() ?: return null
        val relation = session.user.getValue()

        if (relation is User) return relation

        val key = relationKey(relation) ?: return null
        return allUsers().firstOrNull { it.sKey == key }
    }

    private fun open(u: User): String {
        allSessions().forEach { s ->
            TGate.data {
                Session.tms.delete(s)
            }
        }
        val s = Session()
        s.user.setValue(u)
        s.openedAt_ = msToLocalDateTime(Clock.System.now().toEpochMilliseconds())
        TGate.data {
            Session.tms.create(s)
        }
        return json(u)
    }

    fun register(
        name: String,
        identifier: String,
        passwordDigest: String,
        passwordSalt: String,
        nowMs: Double
    ): String {
        val id = identifier.trim().lowercase()
        val digest = passwordDigest.trim().lowercase()
        val salt = passwordSalt.trim()
        if (id.isEmpty() || digest.isEmpty() || salt.isEmpty()) return ""
        if (allUsers().any { it.identifier_.trim().lowercase() == id }) return ""

        val u = User()
        u.name_ = name.trim().ifEmpty { id }
        u.identifier_ = id
        u.passwordHash_ = digest
        u.passwordSalt_ = salt
        u.joinedAt_ = msToLocalDateTime(nowMs.toLong())
        TGate.data {
            User.tms.create(u)
        }
        return "ok"
    }

    fun authSalt(identifier: String): String {
        val id = identifier.trim().lowercase()
        if (id.isEmpty()) return ""
        val u = allUsers().firstOrNull { it.identifier_.trim().lowercase() == id } ?: return ""
        if (u.status_ == "suspended") return ""
        return u.passwordSalt_
    }

    fun login(identifier: String, passwordDigest: String): String {
        val id = identifier.trim().lowercase()
        val digest = passwordDigest.trim().lowercase()
        if (id.isEmpty() || digest.isEmpty()) return ""

        val u = allUsers().firstOrNull { it.identifier_.trim().lowercase() == id } ?: return ""
        if (u.status_ == "suspended") return ""
        if (u.passwordSalt_.isBlank() || u.passwordHash_.isBlank()) return ""
        if (!constantTimeEquals(u.passwordHash_.trim().lowercase(), digest)) return ""

        return open(u)
    }

    fun restoreSession(): String = current()?.let { json(it) } ?: ""

    fun logout() = allSessions().forEach { s ->
        TGate.data {
            Session.tms.delete(s)
        }
    }

    fun users(): String = JsonArray(allUsers().map { JsonPrimitive(json(it)) }).toString()

    fun updateProfile(name: String, bio: String): String {
        val u = current() ?: return ""
        u.name_ = name.trim().ifEmpty { u.name_ }
        u.bio_ = bio
        TGate.data {
            User.tms.update(u)
        }
        return json(u)
    }

    fun deleteAccount() {
        val u = current() ?: return
        logout()
        TGate.data {
            User.tms.delete(u)
        }
    }
}

@JsExport @JsName("ngomaRegister")
fun ngomaRegister(
    name: String,
    identifier: String,
    passwordDigest: String,
    passwordSalt: String,
    nowMs: Double
): String = AccountCore.register(name, identifier, passwordDigest, passwordSalt, nowMs)

@JsExport @JsName("ngomaAuthSalt")
fun ngomaAuthSalt(identifier: String): String = AccountCore.authSalt(identifier)

@JsExport @JsName("ngomaLogin")
fun ngomaLogin(identifier: String, passwordDigest: String): String =
    AccountCore.login(identifier, passwordDigest)

@JsExport @JsName("ngomaRestoreSession")
fun ngomaRestoreSession(): String = AccountCore.restoreSession()

@JsExport @JsName("ngomaLogout")
fun ngomaLogout() = AccountCore.logout()

@JsExport @JsName("ngomaUsers")
fun ngomaUsers(): String = AccountCore.users()

@JsExport @JsName("ngomaUpdateProfile")
fun ngomaUpdateProfile(name: String, bio: String): String = AccountCore.updateProfile(name, bio)

@JsExport @JsName("ngomaDeleteAccount")
fun ngomaDeleteAccount() = AccountCore.deleteAccount()
