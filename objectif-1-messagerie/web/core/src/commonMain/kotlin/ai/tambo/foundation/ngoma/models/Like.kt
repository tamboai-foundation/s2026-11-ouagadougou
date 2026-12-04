package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Like : TModel<Like>() {

    var targetType = TextField().default("post")
    var targetId = TextField().default("")
    var userId = TextField().default("")

    @TMignore var targetType_ by targetType
    @TMignore var targetId_ by targetId
    @TMignore var userId_ by userId

    companion object {
        val tms by lazy { Tms(Like::class) }
    }
}