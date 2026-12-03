# Utilisateurs et session : explication simple

## Le but

Permettre à une personne de **créer un compte**, de **se connecter**, et de **rester connectée** même si elle recharge la page.

Pour cela, on enregistre deux choses dans la base de données :

- les **utilisateurs** (qui a un compte) ;
- la **session** (qui est connecté en ce moment).

## Les étapes

1. Créer la fiche « Utilisateur » : `User.kt`.
2. Créer la fiche « Session » : `Session.kt`.
3. Écrire les actions possibles (s'inscrire, se connecter, se déconnecter...) : `AccountCore.kt`.
4. Brancher l'interface sur ces actions : `account-tm.ts`.
5. Compiler et vérifier que tout fonctionne.

Les trois fichiers `.kt` sont dans `core/src/commonMain/kotlin/ai/tambo/foundation/ngoma/`.

## Les deux fiches (modèles)

Un modèle, c'est comme une fiche à remplir : chaque ligne de la fiche est une information à retenir.

### Fiche Utilisateur (`User`)

| Information | À quoi ça sert |
|---|---|
| `name` | le nom affiché |
| `bio` | la petite description du profil |
| `identifier` | le téléphone ou l'e-mail pour se connecter |
| `passwordHash` | le mot de passe, brouillé (on ne garde jamais le vrai) |
| `joinedAt` | la date d'inscription |
| `status` | l'état du compte : actif, inactif ou suspendu |

Le numéro de la fiche (`id`) est donné automatiquement.

### Fiche Session (`Session`)

| Information | À quoi ça sert |
|---|---|
| `userId` | le numéro de la personne connectée |
| `openedAt` | quand elle s'est connectée |

Il n'y a qu'une seule fiche Session. Tant qu'elle existe, la personne est connectée. Quand elle se déconnecte, on la supprime.

## Les actions (`AccountCore.kt`)

- **S'inscrire** : on vérifie que l'identifiant et le mot de passe ne sont pas vides, et que l'identifiant n'est pas déjà pris. Puis on crée la fiche Utilisateur et la fiche Session.
- **Se connecter** : on cherche l'utilisateur qui a cet identifiant et ce mot de passe. S'il existe (et n'est pas suspendu), on crée la fiche Session.
- **Retrouver la session** : au démarrage, on regarde s'il y a une fiche Session. Si oui, la personne est directement connectée.
- **Se déconnecter** : on supprime la fiche Session.
- **Modifier son profil** : on change le nom et la bio.
- **Supprimer son compte** : on se déconnecte, puis on supprime la fiche Utilisateur.

## Côté interface

- `account-tm.ts` fait le lien entre les écrans et les actions ci-dessus.
- Si le core n'est pas chargé, l'application utilise des données de démonstration (les « mocks »), comme avant.
- L'écran de connexion affiche maintenant les erreurs, par exemple « mot de passe incorrect ».

## Bon à savoir

- Le mot de passe est brouillé avec une méthode simple. C'est suffisant pour une démo, mais pas pour un vrai produit.
- On a changé `DB_VERSION` en `2` : la base repart vide dans les navigateurs.

## Ce qu'il reste à faire

Tester dans le navigateur : créer un compte, recharger la page, et vérifier qu'on est toujours connecté.
