import React, { useCallback, useEffect, useRef, useState } from "react";
import { ArrowLeft, Send, Loader2, Ban, UserMinus, Copy, ImagePlus, Mic, Pencil, Reply, Trash2, X } from "lucide-react";
import { api } from "../lib/useStatus";
import { cn } from "../lib/utils";
import { PlayerHead } from "./player-head";
import { Button } from "./ui/button";
import { Input } from "./ui/input";
import { useT } from "../i18n/context.jsx";
import { Attachment, toBase64 } from "./dm-attachments";
import { preparePhoto, startRecording } from "../lib/dm-capture";

/**
 * One-to-one chat with a friend, sharing the same backend as the in-game client - so a
 * conversation started in game continues here and vice versa.
 *
 * Polls while open rather than holding a socket: the panel is small, the traffic is tiny,
 * and it avoids a reconnect story for something the user has open for a minute at a time.
 */
export function FriendsChat({ friend, skinUrl, onBack, onRemove, onBlock, notify, roomy = false }) {
  const t = useT();
  const [messages, setMessages] = useState([]);
  const [draft, setDraft] = useState("");
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [encrypted, setEncrypted] = useState(false);
  const bottomRef = useRef(null);
  const fileRef = useRef(null);
  const inputRef = useRef(null);
  const recorderRef = useRef(null);
  const [editing, setEditing] = useState(null);
  const [replying, setReplying] = useState(null);
  const [deleting, setDeleting] = useState("");
  const [recording, setRecording] = useState(false);
  const [viewing, setViewing] = useState("");

  const load = useCallback(async () => {
    try {
      const res = await api()?.riverSocial?.("history", { uuid: friend.uuid });
      if (Array.isArray(res?.messages)) setMessages(res.messages);
      setEncrypted(res?.encrypted === true);
    } catch {} finally { setLoading(false); }
  }, [friend.uuid]);

  useEffect(() => {
    setLoading(true);
    setMessages([]);
    setEncrypted(false);
    setDraft("");
    setEditing(null);
    setReplying(null);
    setViewing("");
    load();
    const timer = setInterval(load, 5000);
    return () => {
      clearInterval(timer);
      // A recording belongs to this chat: leaving it throws it away.
      recorderRef.current?.cancel();
      recorderRef.current = null;
      setRecording(false);
    };
  }, [load]);

  useEffect(() => { bottomRef.current?.scrollIntoView({ block: "end" }); }, [messages.length]);

  const failed = (res) => notify?.(res?.message || t("Could not send that."), "error");

  const send = async () => {
    const text = draft.trim();
    if (!text || sending) return;
    setSending(true);
    setDraft("");
    try {
      const res = editing
        ? await api()?.riverSocial?.("edit", { uuid: friend.uuid, id: editing.id, text })
        : await api()?.riverSocial?.("send", { uuid: friend.uuid, text, replyTo: replying?.id });
      if (res?.ok === false) {
        failed(res);
        // Put it back so nothing typed is lost to a failed send.
        setDraft(text);
      } else {
        setEditing(null);
        setReplying(null);
      }
      await load();
    } finally { setSending(false); }
  };

  const sendAttachment = async (text, attach, bytes) => {
    const res = await api()?.riverSocial?.("send", { uuid: friend.uuid, text, attach, data: toBase64(bytes), replyTo: replying?.id });
    if (res?.ok === false) failed(res);
    else setReplying(null);
    await load();
  };

  const sendPhoto = async (file) => {
    if (!file) return;
    setSending(true);
    try {
      const photo = await preparePhoto(file);
      await sendAttachment("Photo", { kind: "photo", w: photo.w, h: photo.h }, photo.bytes);
    } catch {
      notify?.(t("That picture could not be sent."), "error");
    } finally { setSending(false); }
  };

  const finishRecording = async () => {
    const recorder = recorderRef.current;
    if (!recorder) return;
    recorderRef.current = null;
    setRecording(false);
    setSending(true);
    try {
      const note = await recorder.finish();
      // A tap that recorded almost nothing is not a message.
      if (note.ms >= 500) {
        const seconds = Math.floor(note.ms / 1000);
        await sendAttachment(`Voice message ${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`, { kind: "voice", ms: note.ms }, note.bytes);
      }
    } catch {
      notify?.(t("Could not record a voice message."), "error");
    } finally { setSending(false); }
  };

  const record = async () => {
    try {
      recorderRef.current = await startRecording(finishRecording);
      setRecording(true);
    } catch {
      notify?.(t("No microphone available."), "error");
    }
  };

  const cancelRecording = () => {
    recorderRef.current?.cancel();
    recorderRef.current = null;
    setRecording(false);
  };

  const startEdit = (message) => {
    setEditing(message);
    setReplying(null);
    setDraft(message.text);
    inputRef.current?.focus();
  };

  const stopEditing = () => {
    setEditing(null);
    setDraft("");
  };

  const remove = async (message) => {
    if (deleting !== message.id) return setDeleting(message.id);
    setDeleting("");
    const res = await api()?.riverSocial?.("delete", { uuid: friend.uuid, id: message.id });
    if (res?.ok === false) failed(res);
    if (editing?.id === message.id) stopEditing();
    await load();
  };

  const scrollToEnd = () => bottomRef.current?.scrollIntoView({ block: "end" });
  const quoted = replying || editing;
  const byId = new Map(messages.map((message) => [message.id, message]));
  const action = "flex size-5 items-center justify-center rounded text-muted-foreground hover:bg-accent hover:text-foreground";

  return (
    <div className="flex h-full min-h-0 flex-col">
      <div className={cn("flex items-center gap-2 border-b", roomy ? "border-border/60 px-3 py-3" : "border-border px-2 py-2")}>
        <Button size="icon" variant="ghost" className="size-7" onClick={onBack} title={t("Back")}>
          <ArrowLeft className="size-3.5" />
        </Button>
        <PlayerHead skinUrl={skinUrl} name={friend.name} size={22} />
        <div className="min-w-0 flex-1">
          <div className="truncate text-xs font-medium">{friend.name}</div>
          <div className="truncate text-[11px] text-muted-foreground">
            {friend.online ? (friend.server || t("Online")) : t("Offline")}{encrypted ? ` · ${t("Encrypted")}` : ""}
          </div>
        </div>
        <Button size="icon" variant="ghost" className="size-7" title={t("Remove friend")} onClick={onRemove}>
          <UserMinus className="size-3.5" />
        </Button>
        <Button size="icon" variant="ghost" className="size-7" title={t("Block")} onClick={onBlock}>
          <Ban className="size-3.5 text-destructive" />
        </Button>
      </div>

      <div className={cn("min-h-0 flex-1 space-y-2 overflow-y-auto", roomy ? "px-4 py-3" : "px-3 py-2")}>
        {loading ? (
          <div className="flex items-center gap-2 text-[11px] text-muted-foreground">
            <Loader2 className="size-3 animate-spin" /> {t("Loading messages…")}
          </div>
        ) : !messages.length ? (
          <p className="text-[11px] text-muted-foreground">{t("No messages yet. Say hello.")}</p>
        ) : (
          messages.map((message) => {
            const mine = message.from !== friend.uuid;
            const answered = message.replyTo ? byId.get(message.replyTo) : null;
            const actions = message.deleted ? null : (
              <div
                className={cn(
                  "absolute -top-3 z-10 flex items-center rounded border border-border bg-background p-px opacity-0 pointer-events-none group-hover:opacity-100 group-hover:pointer-events-auto focus-within:opacity-100 focus-within:pointer-events-auto",
                  mine ? "right-1" : "left-1",
                  deleting === message.id && "opacity-100 pointer-events-auto"
                )}
              >
                <button type="button" className={action} title={t("Reply")} onClick={() => { setReplying(message); if (editing) stopEditing(); inputRef.current?.focus(); }}>
                  <Reply className="size-3" />
                </button>
                {!message.attach ? (
                  <button type="button" className={action} title={t("Copy")} onClick={() => navigator.clipboard.writeText(message.text)}>
                    <Copy className="size-3" />
                  </button>
                ) : null}
                {mine && !message.attach ? (
                  <button type="button" className={action} title={t("Edit")} onClick={() => startEdit(message)}>
                    <Pencil className="size-3" />
                  </button>
                ) : null}
                {mine ? (
                  <button
                    type="button"
                    className={cn(action, deleting === message.id && "w-auto px-1.5 text-[10px] text-destructive")}
                    title={t("Delete")}
                    onClick={() => remove(message)}
                    onBlur={() => setDeleting("")}
                  >
                    {deleting === message.id ? t("Delete?") : <Trash2 className="size-3" />}
                  </button>
                ) : null}
              </div>
            );
            return (
              <div key={message.id} className={cn("group relative flex", mine ? "justify-end" : "justify-start")}>
                {actions}
                <div
                  className={cn(
                    "max-w-[80%] rounded-md px-2.5 py-1.5 text-xs leading-relaxed break-words",
                    mine ? "bg-primary text-primary-foreground" : "bg-accent",
                    message.deleted && "italic opacity-60"
                  )}
                >
                  {answered && !message.deleted ? (
                    <div className="mb-1 truncate border-l-2 border-current pl-1.5 text-[10px] opacity-70">
                      {answered.deleted ? t("Message deleted") : answered.text}
                    </div>
                  ) : null}
                  {message.deleted ? t("Message deleted")
                    : message.attach ? <Attachment uuid={friend.uuid} attach={message.attach} onOpen={setViewing} onShown={scrollToEnd} notify={notify} />
                    : message.text}
                  {message.editedAt ? <span className="ml-1.5 text-[10px] opacity-60">{t("Edited")}</span> : null}
                </div>
              </div>
            );
          })
        )}
        <div ref={bottomRef} />
      </div>

      <div className={cn("border-t", roomy ? "border-border/60 p-3" : "border-border p-2")}>
        {quoted ? (
          <div className="mb-1.5 flex items-center gap-2 text-[11px] text-muted-foreground">
            <span className="shrink-0 font-medium">{editing ? t("Editing") : t("Replying to")}</span>
            <span className="min-w-0 flex-1 truncate">{quoted.text}</span>
            <button type="button" className={action} title={t("Cancel")} onClick={() => (editing ? stopEditing() : setReplying(null))}>
              <X className="size-3" />
            </button>
          </div>
        ) : null}
        {recording ? (
          <div className="flex h-8 items-center gap-1.5">
            <span className="size-2 rounded-full bg-destructive" />
            <span className="flex-1 text-xs">{t("Recording")}</span>
            <Button size="icon" variant="ghost" className="size-8 shrink-0" title={t("Cancel")} onClick={cancelRecording}>
              <Trash2 className="size-3.5" />
            </Button>
            <Button size="icon" className="size-8 shrink-0" title={t("Send")} onClick={finishRecording}>
              <Send className="size-3.5" />
            </Button>
          </div>
        ) : (
          <div className="flex items-center gap-1.5">
            <input
              ref={fileRef}
              type="file"
              accept="image/png,image/jpeg,image/webp"
              className="hidden"
              onChange={(e) => { sendPhoto(e.target.files?.[0]); e.target.value = ""; }}
            />
            <Button size="icon" variant="ghost" className="size-8 shrink-0" title={t("Send a photo")} disabled={sending || !!editing} onClick={() => fileRef.current?.click()}>
              <ImagePlus className="size-3.5" />
            </Button>
            <Input
              ref={inputRef}
              value={draft}
              placeholder={t("Message {name}", { name: friend.name })}
              className="h-8 text-xs"
              maxLength={512}
              onChange={(e) => setDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") send();
                if (e.key === "Escape") { if (editing) stopEditing(); else setReplying(null); }
              }}
            />
            {draft.trim() || editing ? (
              <Button size="icon" className="size-8 shrink-0" title={t("Send")} onClick={send} disabled={sending || !draft.trim()}>
                {sending ? <Loader2 className="size-3.5 animate-spin" /> : <Send className="size-3.5" />}
              </Button>
            ) : (
              <Button size="icon" variant="ghost" className="size-8 shrink-0" title={t("Record a voice message")} disabled={sending} onClick={record}>
                {sending ? <Loader2 className="size-3.5 animate-spin" /> : <Mic className="size-3.5" />}
              </Button>
            )}
          </div>
        )}
      </div>

      {viewing ? (
        <button type="button" className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-8" onClick={() => setViewing("")} title={t("Close")}>
          <img src={viewing} alt={t("Photo")} className="max-h-full max-w-full object-contain" />
        </button>
      ) : null}
    </div>
  );
}
