package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.field.advanced.TimeField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class PostComment : TModel<PostComment>() {

    var post = ModelField(Post::class)
    var author = ModelField(User::class)
    var text = TextField().default("")
    var time = TimeField()
    var parent = ModelField(PostComment::class)
    var edited = BoolField().default(false)
    var deleted = BoolField().default(false)

    @TMignore var post_ by post
    @TMignore var author_ by author
    @TMignore var text_ by text
    @TMignore var time_ by time
    @TMignore var parent_ by parent
    @TMignore var edited_ by edited
    @TMignore var deleted_ by deleted

    companion object {
        val tms by lazy { Tms(PostComment::class) }
    }
}
