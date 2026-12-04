package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class PostComment : TModel<PostComment>() {

    var postId = TextField().default("")
    var authorId = TextField().default("")
    var text = TextField().default("")
    var time = TextField().default("0")
    var parentId = TextField().default("")
    var edited = BoolField().default(false)
    var deleted = BoolField().default(false)

    @TMignore var postId_ by postId
    @TMignore var authorId_ by authorId
    @TMignore var text_ by text
    @TMignore var time_ by time
    @TMignore var parentId_ by parentId
    @TMignore var edited_ by edited
    @TMignore var deleted_ by deleted

    companion object {
        val tms by lazy { Tms(PostComment::class) }
    }
}