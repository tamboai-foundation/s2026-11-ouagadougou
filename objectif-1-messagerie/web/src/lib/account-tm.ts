import { tmCore } from './tm'
import { setME } from './mock'
import type { AccountBridge, User } from './types'

const parse = (raw: string): User | null => (raw ? (JSON.parse(raw) as User) : null)
const check = (raw: string) => {
  if (raw.startsWith('ERR:')) {
    console.error('[core]', raw)
    throw new Error('Erreur interne : ' + raw.slice(4, 140))
  }
  return raw
}

async function empreinte(motDePasse: string, sel: string): Promise<string> {
  const enc = new TextEncoder()
  const cle = await crypto.subtle.importKey(
    'raw',
    enc.encode(motDePasse),
    'PBKDF2',
    false,
    ['deriveBits']
  )
  const bits = await crypto.subtle.deriveBits(
    { name: 'PBKDF2', hash: 'SHA-256', salt: enc.encode(sel), iterations: 120000 },
    cle,
    256
  )
  return Array.from(new Uint8Array(bits))
    .map((o) => o.toString(16).padStart(2, '0'))
    .join('')
}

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
    setME(user?.id ?? null)
    return user
  }

  async login(identifier: string, password: string) {
    const c = tmCore()
    if (!c) return this.fallback.login(identifier, password)
    const salt = typeof c.ngomaAuthSalt === 'function' ? check(c.ngomaAuthSalt(identifier)) : ''
    if (!salt) throw new Error('Identifiant ou mot de passe incorrect')
    const digest = await empreinte(password, salt)
    const u = parse(check(c.ngomaLogin(identifier, digest)))
    if (!u) throw new Error('Identifiant ou mot de passe incorrect')
    this.refresh()
    setME(u.id)
    return u
  }

  async register(name: string, identifier: string, password: string) {
    const c = tmCore()
    if (!c) return this.fallback.register(name, identifier, password)
    const salt = crypto.randomUUID()
    const digest = await empreinte(password, salt)
    const res = check(c.ngomaRegister(name, identifier, digest, salt, Date.now()))
    if (!res) throw new Error('Identifiant déjà utilisé ou informations invalides')
    let u: User | null = null
    for (let i = 0; i < 10 && !u; i++) {
      u = parse(check(c.ngomaLogin(identifier, digest)))
      if (!u) await new Promise((r) => setTimeout(r, 100))
    }
    if (!u) throw new Error('Compte créé, mais la connexion a échoué')
    this.refresh()
    setME(u.id)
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
    return this.cache.filter(
      (u) => !q || u.name.toLowerCase().includes(q) || (u.bio ?? '').toLowerCase().includes(q)
    )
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
