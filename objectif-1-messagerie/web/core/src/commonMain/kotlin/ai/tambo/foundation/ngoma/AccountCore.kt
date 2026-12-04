@file:OptIn(ExperimentalJsExport::class)

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.models.Session
import ai.tambo.foundation.ngoma.models.User
import ai.tambo.tmodeler.ms.ext.filter
import ai.tambo.tmodeler.ms.ext.lazy
import kotlinx.datetime.Clock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.js.JsName

/**
 * Utilisateurs + session persistante. Les résultats sont renvoyés en JSON (String) ;
 * une chaîne vide signifie « aucun résultat / refus ».
 * NB : l'empreinte du mot de passe est un hachage simple (démo), pas un hachage cryptographique.
 */
object AccountCore {
    private fun allUsers(): List<User> = User.tms.with(User()).lazy().filter().coreBuild().toList()
    private fun allSessions(): List<Session> = Session.tms.with(Session()).lazy().filter().coreBuild().toList()

    private fun hash(identifier: String, password: String): String {
        var h = 1125899906842597L
        for (c in "ngoma|$identifier|$password") h = 31 * h + c.code
        return h.toString(16)
    }

    private fun idString(u: User): String {
        val raw = u.id.toString().trim()
        if (raw.isEmpty() || raw == "{}") return ""
        return Regex("""\d+""").find(raw)?.value ?: ""
    }

    private fun json(u: User) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(idString(u).toDoubleOrNull() ?: 0.0),
            "name" to JsonPrimitive(u.name_),
            "bio" to JsonPrimitive(u.bio_),
            "joinedAt" to JsonPrimitive(u.joinedAt_.toDoubleOrNull() ?: 0.0),
            "status" to JsonPrimitive(u.status_),
        )
    ).toString()

    private fun byId(id: String): User? = allUsers().firstOrNull { idString(it) == id }
    private fun current(): User? = allSessions().lastOrNull()?.let { byId(it.userId_) }

    private fun open(u: User): String {
        allSessions().forEach { it.idelete() }
        val s = Session()
        s.userId_ = idString(u)
        s.openedAt_ = Clock.System.now().toEpochMilliseconds().toString()
        s.isave()
        return json(u)
    }

    fun register(name: String, identifier: String, password: String, nowMs: Double): String {
        val id = identifier.trim().lowercase()
        if (id.isEmpty() || password.isEmpty() || allUsers().any { it.identifier_ == id }) return ""
        val u = User()
        u.name_ = name.trim().ifEmpty { id }
        u.identifier_ = id
        u.passwordHash_ = hash(id, password)
        u.joinedAt_ = nowMs.toLong().toString()
        u.isave()
        return open(u)
    }

    fun login(identifier: String, password: String): String {
        val id = identifier.trim().lowercase()
        val u = allUsers().firstOrNull { it.identifier_ == id && it.passwordHash_ == hash(id, password) } ?: return ""
        if (u.status_ == "suspended") return ""
        return open(u)
    }

    fun restoreSession(): String = current()?.let { json(it) } ?: ""

    fun logout() = allSessions().forEach { it.idelete() }

    fun users(): String = JsonArray(allUsers().map { JsonPrimitive(json(it)) }).toString()

    fun updateProfile(name: String, bio: String): String {
        val u = current() ?: return ""
        u.name_ = name.trim().ifEmpty { u.name_ }
        u.bio_ = bio
        u.isave()
        return json(u)
    }

    fun deleteAccount() {
        val u = current() ?: return
        logout()
        u.idelete()
    }
}

@JsExport @JsName("ngomaRegister")
fun ngomaRegister(name: String, identifier: String, password: String, nowMs: Double): String = AccountCore.register(name, identifier, password, nowMs)

@JsExport @JsName("ngomaLogin")
fun ngomaLogin(identifier: String, password: String): String = AccountCore.login(identifier, password)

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