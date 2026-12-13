import { useEffect, useState } from "react";
import {
  accountBridge,
  type Conversation,
  type Message,
  type MessagingBridge,
  type User,
} from "../lib/bridge";
import ConversationView from "./ConversationView";

const FILTERS = ["Toutes", "Non lues", "Épinglées", "Archivées"] as const;
type Filter = (typeof FILTERS)[number];

export function useBridge<T>(
  bridge: { subscribe(listener: () => void): () => void },
  read: () => T,
): T {
  const [version, setVersion] = useState(0);
  useEffect(() => bridge.subscribe(() => setVersion((v) => v + 1)), [bridge]);
  void version;
  return read();
}

export const hour = (t: number) =>
  new Date(t).toLocaleTimeString("fr-FR", {
    hour: "2-digit",
    minute: "2-digit",
  });

export function Avatar({ name, size = 44 }: { name: string; size?: number }) {
  return (
    <div
      className="rounded-full bg-brand-100 text-brand-dark font-bold flex items-center justify-center shrink-0"
      style={{ width: size, height: size, fontSize: size / 2.4 }}
    >
      {name.slice(0, 1).toUpperCase()}
    </div>
  );
}

function peerLabel(c: Conversation): string {
  return c.peerName?.trim() || c.title;
}

export default function Home({
  user,
  bridge,
  onLogout,
  openChatWith,
  onChatOpened,
}: {
  user: User;
  bridge: MessagingBridge;
  onLogout: () => void;
  openChatWith?: User | null;
  onChatOpened?: () => void;
}) {
  const convs = useBridge(bridge, () => bridge.conversations());
  const users = useBridge(accountBridge, () =>
    accountBridge.users("").filter((u) => u.id !== user.id),
  );
  const [selected, setSelected] = useState<number | null>(null);
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<Filter>("Toutes");

  const [showCreateModal, setShowCreateModal] = useState(false);
  const [newTitle, setNewTitle] = useState("");
  const [targetUserId, setTargetUserId] = useState<number | "">("");
  const [formError, setFormError] = useState("");
  const [creating, setCreating] = useState(false);

  const shown = convs
    .filter((c) => {
      if (filter === "Archivées") return c.archived;
      if (c.archived) return false;
      if (filter === "Non lues") return c.unread > 0;
      if (filter === "Épinglées") return c.pinned;
      return true;
    })
    .filter((c) => {
      const q = query.toLowerCase();
      return (
        c.title.toLowerCase().includes(q) ||
        (c.peerName ?? "").toLowerCase().includes(q)
      );
    })
    .sort((a, b) => Number(b.pinned) - Number(a.pinned));

  const current = convs.find((c) => c.id === selected);

  useEffect(() => {
    if (!openChatWith) return;
    setNewTitle("");
    setTargetUserId(openChatWith.id);
    setFormError("");
    setShowCreateModal(true);
    onChatOpened?.();
  }, [openChatWith, onChatOpened]);

  function openCreateModal() {
    setNewTitle("");
    setTargetUserId(users[0]?.id ?? "");
    setFormError("");
    setShowCreateModal(true);
  }

  async function handleCreateConversation(e: React.FormEvent) {
    e.preventDefault();
    const cleanTitle = newTitle.trim();

    if (!cleanTitle) {
      setFormError("Saisissez un nom de conversation.");
      return;
    }

    if (!targetUserId) {
      setFormError("Sélectionnez un utilisateur pour créer la conversation.");
      return;
    }

    setCreating(true);
    try {
      const createdId = bridge.createConversation(
        cleanTitle,
        Number(targetUserId),
      );

      let found = createdId > 0 ? createdId : 0;
      for (let i = 0; i < 10 && !found; i++) {
        await new Promise((r) => setTimeout(r, 100));
        found = bridge
          .conversations()
          .filter((c) => c.title === cleanTitle)
          .reduce((max, c) => Math.max(max, c.id), 0);
      }

      if (found) setSelected(found);
      setShowCreateModal(false);
      setNewTitle("");
      setTargetUserId("");
      setFormError("");
    } finally {
      setCreating(false);
    }
  }

  return (
    <div className="h-full flex bg-page">
      <aside className="w-[360px] shrink-0 bg-white border-r border-hairline flex flex-col">
        <div className="flex items-center gap-3 p-4">
          <Avatar name={user.name} size={36} />
          <h2 className="font-extrabold text-xl flex-1">Messages</h2>
          <button
            className="text-sm font-semibold text-brand"
            onClick={openCreateModal}
          >
            + Nouveau
          </button>
          <button className="text-sm text-secondary" onClick={onLogout}>
            Quitter
          </button>
        </div>
        <div className="px-3">
          <input
            className="w-full rounded-xl bg-muted px-4 py-2.5 text-sm outline-none"
            placeholder="Rechercher"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </div>
        <div className="flex gap-2 p-3">
          {FILTERS.map((f) => (
            <button
              key={f}
              onClick={() => setFilter(f)}
              className={`rounded-full px-3 py-1.5 text-[13px] font-medium ${f === filter ? "bg-brand text-white" : "bg-muted text-secondary"}`}
            >
              {f}
            </button>
          ))}
        </div>
        <div className="flex-1 overflow-y-auto border-t border-hairline">
          {shown.map((c) => (
            <Row
              key={c.id}
              c={c}
              last={bridge.lastMessage(c.id)}
              active={c.id === selected}
              onClick={() => {
                setSelected(c.id);
                bridge.markRead(c.id);
              }}
            />
          ))}
        </div>
      </aside>
      <main className="flex-1 min-w-0">
        {current ? (
          <ConversationView
            key={current.id}
            conv={current}
            bridge={bridge}
            currentUserId={user.id}
          />
        ) : (
          <div className="h-full flex flex-col items-center justify-center text-secondary">
            <p className="text-3xl font-extrabold text-brand">NGoma</p>
            <p>Sélectionnez une conversation</p>
          </div>
        )}
      </main>

      {showCreateModal && (
        <div className="fixed inset-0 z-30 bg-black/40 flex items-center justify-center p-4">
          <form
            onSubmit={handleCreateConversation}
            className="bg-white rounded-2xl border border-hairline w-full max-w-md p-5 flex flex-col gap-4 shadow-xl"
          >
            <h3 className="font-extrabold text-lg">Nouvelle conversation</h3>

            <label className="flex flex-col gap-1 text-sm font-medium">
              Nom de la conversation
              <input
                type="text"
                autoFocus
                className="rounded-xl bg-muted px-3.5 py-2.5 text-sm outline-none"
                placeholder="Ex. Projet NGoma"
                value={newTitle}
                onChange={(e) => {
                  setNewTitle(e.target.value);
                  setFormError("");
                }}
              />
            </label>

            <label className="flex flex-col gap-1 text-sm font-medium">
              Destinataire (utilisateur)
              <select
                className="rounded-xl bg-muted px-3.5 py-2.5 text-sm outline-none"
                value={targetUserId}
                onChange={(e) => {
                  setTargetUserId(e.target.value ? Number(e.target.value) : "");
                  setFormError("");
                }}
              >
                <option value="">-- Choisir un utilisateur --</option>
                {users.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.name}
                  </option>
                ))}
              </select>
            </label>

            {users.length === 0 && (
              <p className="text-xs text-secondary">
                Aucun autre utilisateur disponible pour démarrer une discussion.
              </p>
            )}

            {formError && (
              <p className="text-xs text-red-600 font-medium">{formError}</p>
            )}

            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                disabled={creating}
                className="rounded-xl px-4 py-2 text-sm text-secondary hover:bg-page disabled:opacity-40"
                onClick={() => setShowCreateModal(false)}
              >
                Annuler
              </button>
              <button
                type="submit"
                disabled={!newTitle.trim() || !targetUserId || creating}
                className="rounded-xl bg-brand hover:bg-brand-dark disabled:opacity-40 text-white text-sm font-semibold px-4 py-2 flex items-center gap-2"
              >
                {creating && (
                  <span className="w-4 h-4 rounded-full border-2 border-white/40 border-t-white animate-spin" />
                )}
                {creating ? "Création…" : "Créer"}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}

function Row({
  c,
  last,
  active,
  onClick,
}: {
  c: Conversation;
  last?: Message;
  active: boolean;
  onClick: () => void;
}) {
  const mainName = peerLabel(c);
  const showSubTitle = Boolean(c.peerName?.trim() && c.title && c.title !== c.peerName);

  return (
    <button
      onClick={onClick}
      className={`w-full flex items-center gap-3 px-4 py-3 text-left border-b border-hairline ${active ? "bg-brand-50" : "hover:bg-page"}`}
    >
      <Avatar name={mainName} />
      <div className="flex-1 min-w-0">
        <div className="flex items-center gap-1">
          <span className="font-semibold truncate flex-1">
            {c.pinned ? "📌 " : ""}
            {mainName}
            {showSubTitle ? ` (${c.title})` : ""}
          </span>
          {last && (
            <span className="text-xs text-secondary/70">{hour(last.time)}</span>
          )}
        </div>
        <p className="text-[13px] text-secondary truncate">
          {last ? last.text || "Pièce jointe" : "Aucun message"}
        </p>
      </div>
      {c.muted && <span>🔕</span>}
      {c.unread > 0 && (
        <span className="bg-brand text-white text-xs font-bold rounded-full px-2 py-0.5">
          {c.unread}
        </span>
      )}
    </button>
  );
}
