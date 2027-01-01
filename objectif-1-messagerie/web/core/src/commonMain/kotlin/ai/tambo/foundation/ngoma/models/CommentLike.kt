package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class CommentLike : TModel<CommentLike>() {

    var comment = ModelField(PostComment::class)
    var user = ModelField(User::class)
    var pairKey = TextField().default("").unique()

    @TMignore var pairKey_ by pairKey

    companion object {
        val tms by lazy { Tms(CommentLike::class) }
    }
}
