package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class MessageReaction : TModel<MessageReaction>() {

    var messageId = TextField().default("")
    var userId = TextField().default("")
    var emoji = TextField().default("")

    @TMignore var messageId_ by messageId
    @TMignore var userId_ by userId
    @TMignore var emoji_ by emoji

    companion object {
        val tms by lazy { Tms(MessageReaction::class) }
    }
}