package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

/** Contrat UI `User` (id, name, bio, joinedAt) + identifiant de connexion et empreinte du mot de passe. */
class User : TModel<User>() {

    var name = TextField().default("")
    var bio = TextField().default("")
    var identifier = TextField().default("")
    var passwordHash = TextField().default("")
    /** Millisecondes depuis l'epoch, en texte (évite toute perte de précision). */
    var joinedAt = TextField().default("0")
    var status = TextField().default("active")

    @TMignore var name_ by name
    @TMignore var bio_ by bio
    @TMignore var identifier_ by identifier
    @TMignore var passwordHash_ by passwordHash
    @TMignore var joinedAt_ by joinedAt
    @TMignore var status_ by status

    companion object {
        val tms by lazy { Tms(User::class) }
    }
}
