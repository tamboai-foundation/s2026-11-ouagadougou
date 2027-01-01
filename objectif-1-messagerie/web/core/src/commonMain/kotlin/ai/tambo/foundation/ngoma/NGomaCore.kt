@file:OptIn(ExperimentalJsExport::class)

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.generated.registerAllTModels
import ai.tambo.foundation.ngoma.models.CommentLike
import ai.tambo.foundation.ngoma.models.ConversationMember
import ai.tambo.foundation.ngoma.models.Note
import ai.tambo.foundation.ngoma.models.PostLike
import ai.tambo.tmodeler.ms.ext.coreBuild
import ai.tambo.tmodeler.ms.ext.create
import ai.tambo.tmodeler.ms.ext.filter
import ai.tambo.tmodeler.ms.ext.lazy
import ai.tambo.tmodeler.scheduler.TGate
import ai.tambo.tmodeler.tmodelerInit
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.js.JsName

object NGomaCore {
    const val DB_VERSION = 6

    private var ready = false

    fun init(dbName: String): Boolean {
        if (ready) return true
        registerAllTModels()
        val requiredModels = listOf(
            ConversationMember::class,
            PostLike::class,
            CommentLike::class
        )
        if (requiredModels.any { it.simpleName == null }) return false
        if (!tmodelerInit("$dbName-$DB_VERSION")) return false
        ready = true
        return true
    }

    fun createNote(title: String, content: String): Double {
        val note = Note()
        note.title_ = title
        note.content_ = content
        TGate.data {
            Note.tms.create(note)
        }
        return 1.0
    }

    fun noteCount(): Double = Note.tms.with(Note()).lazy().filter().coreBuild().size.toDouble()
}

@JsExport
@JsName("ngomaInit")
fun ngomaInit(dbName: String): Boolean = NGomaCore.init(dbName)

@JsExport
@JsName("ngomaCreateNote")
fun ngomaCreateNote(title: String, content: String): Double = NGomaCore.createNote(title, content)

@JsExport
@JsName("ngomaNoteCount")
fun ngomaNoteCount(): Double = NGomaCore.noteCount()
