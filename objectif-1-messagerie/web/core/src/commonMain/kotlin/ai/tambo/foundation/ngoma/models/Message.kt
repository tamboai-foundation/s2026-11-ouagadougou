package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.field.advanced.ListField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Message : TModel<Message>() {

    var conversation = ModelField(Conversation::class)
    var author = ModelField(User::class)
    var text = TextField().default("")
    var time = TextField().default("0")
    var replyTo = ModelField(Message::class)
    var edited = BoolField().default(false)
    var deleted = BoolField().default(false)
    var attachment = TextField().default("")
    var reactions = ListField(MessageReaction::class)

    @TMignore var text_ by text
    @TMignore var time_ by time
    @TMignore var edited_ by edited
    @TMignore var deleted_ by deleted
    @TMignore var attachment_ by attachment

    companion object {
        val tms by lazy { Tms(Message::class) }
    }
}
