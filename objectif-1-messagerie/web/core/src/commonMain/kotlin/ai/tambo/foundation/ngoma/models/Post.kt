package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.field.advanced.ListField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Post : TModel<Post>() {

    var author = ModelField(User::class)
    var caption = TextField().default("")
    var mediaUrl = TextField().default("")
    var mediaType = TextField().default("")
    var time = TextField().default("0")
    var edited = BoolField().default(false)
    var comments = ListField(PostComment::class)
    var likes = ListField(Like::class)

    @TMignore var caption_ by caption
    @TMignore var mediaUrl_ by mediaUrl
    @TMignore var mediaType_ by mediaType
    @TMignore var time_ by time
    @TMignore var edited_ by edited

    companion object {
        val tms by lazy { Tms(Post::class) }
    }
}
