import { AccountBridgeTM } from './account-tm'
import { MessagingBridgeTM } from './messaging-tm'
import { VideoBridgeTM } from './video-tm'
import { AccountBridgeMock, VideoBridgeMock } from './mock'
import type { AccountBridge, MessagingBridge, VideoBridge } from './types'

// Point de bascule mock -> TModeler : remplacer ces trois instances par des implémentations qui appellent le core Kotlin/Wasm.
// Compte : TModeler (User + Session persistante) quand le core est chargé, sinon mock.
export const accountBridge: AccountBridge = new AccountBridgeTM(new AccountBridgeMock())
export const messagingBridge: MessagingBridge = new MessagingBridgeTM()
export const videoBridge: VideoBridge = new VideoBridgeTM(new VideoBridgeMock())

export * from './types'
export { ME } from './mock'
