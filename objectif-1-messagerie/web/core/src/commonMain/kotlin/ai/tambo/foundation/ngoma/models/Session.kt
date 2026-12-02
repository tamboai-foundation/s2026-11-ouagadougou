package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

/** Session persistante : une seule ligne, qui désigne l'utilisateur connecté. Elle survit au rechargement de la page. */
class Session : TModel<Session>() {

    var userId = TextField().default("")
    var openedAt = TextField().default("0")

    @TMignore var userId_ by userId
    @TMignore var openedAt_ by openedAt

    companion object {
        val tms by lazy { Tms(Session::class) }
    }
}
