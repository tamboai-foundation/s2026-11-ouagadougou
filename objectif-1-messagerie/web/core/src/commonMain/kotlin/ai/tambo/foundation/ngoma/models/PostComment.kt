package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class PostComment : TModel<PostComment>() {

    var post = ModelField(Post::class)
    var postKey = TextField().default("")
    var author = ModelField(User::class)
    var text = TextField().default("")
    var time = TextField().default("0")
    var parent = ModelField(PostComment::class)
    var parentKey = TextField().default("")
    var edited = BoolField().default(false)
    var deleted = BoolField().default(false)

    @TMignore var postKey_ by postKey
    @TMignore var text_ by text
    @TMignore var time_ by time
    @TMignore var parentKey_ by parentKey
    @TMignore var edited_ by edited
    @TMignore var deleted_ by deleted

    companion object {
        val tms by lazy { Tms(PostComment::class) }
    }
}
