import { tmCore, tmCurrentUserId } from './tm'
import { setME } from './mock'
import type { AccountBridge, User } from './types'

const parse = (raw: string): User | null => (raw ? (JSON.parse(raw) as User) : null)

export class AccountBridgeTM implements AccountBridge {
  private listeners = new Set<() => void>()
  private cache: User[] = []

  constructor(private fallback: AccountBridge) {
    fallback.subscribe(() => this.emit())
  }

  private emit() {
    this.listeners.forEach((l) => l())
  }
  private refresh() {
    const c = tmCore()
    if (c) this.cache = (JSON.parse(c.ngomaUsers()) as string[]).map((r) => JSON.parse(r) as User)
  }

  subscribe(listener: () => void) {
    this.listeners.add(listener)
    return () => this.listeners.delete(listener)
  }
  async restoreSession() {
    const c = tmCore()
    if (!c) return this.fallback.restoreSession()
    this.refresh()
    const user = parse(c.ngomaRestoreSession())
    setME(tmCurrentUserId())
    return user
  }
  async login(identifier: string, password: string) {
    const c = tmCore()
    if (!c) return this.fallback.login(identifier, password)
    const u = parse(c.ngomaLogin(identifier, password))
    if (!u) throw new Error('Identifiant ou mot de passe incorrect')
    this.refresh()
    setME(tmCurrentUserId())
    return u
  }
  async register(name: string, identifier: string, password: string) {
    const c = tmCore()
    if (!c) return this.fallback.register(name, identifier, password)
    const u = parse(c.ngomaRegister(name, identifier, password, Date.now()))
    if (!u) throw new Error('Identifiant déjà utilisé ou informations invalides')
    this.refresh()
    setME(tmCurrentUserId())
    return u
  }
  async logout() {
    const c = tmCore()
    if (!c) return this.fallback.logout()
    c.ngomaLogout()
    setME(null)
  }
  users(query = '') {
    if (!tmCore()) return this.fallback.users(query)
    const q = query.trim().toLowerCase()
    return this.cache.filter((u) => !q || u.name.toLowerCase().includes(q) || (u.bio ?? '').toLowerCase().includes(q))
  }
  user(id: number) {
    return tmCore() ? this.cache.find((u) => u.id === id) : this.fallback.user(id)
  }
  updateProfile(patch: { name?: string; bio?: string }) {
    const c = tmCore()
    if (!c) return this.fallback.updateProfile(patch)
    const me = parse(c.ngomaRestoreSession())
    if (!me) return
    c.ngomaUpdateProfile(patch.name ?? me.name, patch.bio ?? me.bio ?? '')
    this.refresh()
    this.emit()
  }
  async deleteAccount() {
    const c = tmCore()
    if (!c) return this.fallback.deleteAccount()
    c.ngomaDeleteAccount()
    setME(null)
    this.refresh()
    this.emit()
  }
}
