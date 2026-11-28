package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.field.common.IntField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Message : TModel<Message>() {

    var conversationId = IntField().default(0)
    var authorId = IntField().default(0)
    var text = TextField().default("")
    var time = TextField().default("0")
    var replyToId = IntField().default(0)
    var edited = BoolField().default(false)
    var deleted = BoolField().default(false)
    var attachment = TextField().default("")

    @TMignore var conversationId_ by conversationId
    @TMignore var authorId_ by authorId
    @TMignore var text_ by text
    @TMignore var time_ by time
    @TMignore var replyToId_ by replyToId
    @TMignore var edited_ by edited
    @TMignore var deleted_ by deleted
    @TMignore var attachment_ by attachment

    companion object {
        val tms by lazy { Tms(Message::class) }
    }
}