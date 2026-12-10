import { AccountBridgeTM } from './account-tm'
import { AccountBridgeMock, MessagingBridgeMock, VideoBridgeMock } from './mock'
import type { AccountBridge, MessagingBridge, VideoBridge } from './types'
import { VideoBridgeTM } from './video-tm'

export const accountBridge: AccountBridge = new AccountBridgeTM(new AccountBridgeMock())
export const messagingBridge: MessagingBridge = new MessagingBridgeMock()
export const videoBridge: VideoBridge = new VideoBridgeTM(new VideoBridgeMock())

export * from './types'
export { ME } from './mock'
