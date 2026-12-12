// Stockage des photos et vidéos dans IndexedDB. Le core ne garde qu'une référence "idb:<clé>".
const DB_NAME = 'ngoma_media'
const STORE = 'files'

const urls = new Map<string, string>() // référence -> blob: URL
const loading = new Set<string>()
const listeners = new Set<() => void>()

export function onMediaLoaded(listener: () => void) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, 1)
    req.onupgradeneeded = () => req.result.createObjectStore(STORE)
    req.onsuccess = () => resolve(req.result)
    req.onerror = () => reject(req.error)
  })
}

/** Enregistre le fichier et renvoie la référence à mettre dans mediaUrl. */
export async function saveMedia(file: File): Promise<string> {
  const key = `m_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`
  const db = await openDb()
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite')
    tx.objectStore(STORE).put(file, key)
    tx.oncomplete = () => resolve()
    tx.onerror = () => reject(tx.error)
  })
  const ref = `idb:${key}`
  urls.set(ref, URL.createObjectURL(file))
  return ref
}

/** Renvoie une URL lisible. Pour une référence pas encore chargée : '' puis notification quand elle est prête. */
export function resolveMedia(ref: string): string {
  if (!ref.startsWith('idb:')) return ref
  const known = urls.get(ref)
  if (known) return known
  if (!loading.has(ref)) {
    loading.add(ref)
    void (async () => {
      try {
        const db = await openDb()
        const blob = await new Promise<Blob | undefined>((resolve, reject) => {
          const req = db.transaction(STORE).objectStore(STORE).get(ref.slice(4))
          req.onsuccess = () => resolve(req.result as Blob | undefined)
          req.onerror = () => reject(req.error)
        })
        if (blob) {
          urls.set(ref, URL.createObjectURL(blob))
          listeners.forEach((l) => l())
        }
      } catch (err) {
        console.error('[media] lecture impossible:', err)
      } finally {
        loading.delete(ref)
      }
    })()
  }
  return ''
}