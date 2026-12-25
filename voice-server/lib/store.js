import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";

const EMPTY_STATE = () => ({
  users: {},          // userId -> { id, tokenHash, displayName, gamertag, friendCode, status, createdAt, lastSeenAt }
  friendships: [],    // { id, fromId, toId, status: "PENDING"|"ACCEPTED", createdAt }
  groups: [],         // { id, name, ownerId, memberIds: [], roomId, createdAt }
  messages: [],       // { id, fromId, toId, groupId, text, createdAt }
  invites: [],        // { id, fromId, toId, roomId, roomName, createdAt, read }
  rooms: [],          // persisted rooms (public/custom)
});

export class PersistentStore {
  constructor(filePath) {
    this.filePath = path.resolve(filePath);
    this.state = EMPTY_STATE();
    this.saveTimer = null;
    this.load();
  }

  load() {
    try {
      if (fs.existsSync(this.filePath)) {
        const raw = fs.readFileSync(this.filePath, "utf8");
        const parsed = JSON.parse(raw);
        this.state = { ...EMPTY_STATE(), ...parsed };
      } else {
        fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
        this.ensureDefaultRoom();
        this.saveSync();
      }
    } catch (err) {
      console.error("[store] Failed to load store, starting fresh:", err.message);
      this.state = EMPTY_STATE();
    }
    this.ensureDefaultRoom();
  }

  ensureDefaultRoom() {
    if (!this.state.rooms.some((r) => r.id === "lobby-global")) {
      this.state.rooms.unshift({
        id: "lobby-global",
        name: "Survival Lobby",
        code: "LOBBY1",
        ownerId: "system",
        isPublic: true,
        proximityEnabled: false,
        proximityRadius: 40,
        curve: "LINEAR",
        teamChannelOnly: false,
        maxParticipants: 16,
        createdAt: Date.now(),
      });
    }
    if (!this.state.rooms.some((r) => r.id === "smp-proximity")) {
      this.state.rooms.push({
        id: "smp-proximity",
        name: "SMP Proximity Voice",
        code: "PROX01",
        ownerId: "system",
        isPublic: true,
        proximityEnabled: true,
        proximityRadius: 40,
        curve: "LINEAR",
        teamChannelOnly: false,
        maxParticipants: 24,
        createdAt: Date.now(),
      });
    }
  }

  scheduleSave() {
    if (this.saveTimer) return;
    this.saveTimer = setTimeout(() => {
      this.saveTimer = null;
      this.saveSync();
    }, 500);
  }

  saveSync() {
    try {
      fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
      const tmp = `${this.filePath}.tmp`;
      fs.writeFileSync(tmp, JSON.stringify(this.state, null, 2), "utf8");
      fs.renameSync(tmp, this.filePath);
    } catch (err) {
      console.error("[store] Failed to persist store:", err.message);
    }
  }

  hashToken(token) {
    return crypto.createHash("sha256").update(token).digest("hex");
  }

  generateFriendCode() {
    const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    let code = "";
    const bytes = crypto.randomBytes(6);
    for (let i = 0; i < 6; i++) {
      code += alphabet[bytes[i] % alphabet.length];
    }
    return `MC-${code.slice(0, 3)}-${code.slice(3, 6)}`;
  }

  generateRoomCode() {
    const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    let code = "";
    const bytes = crypto.randomBytes(6);
    for (let i = 0; i < 6; i++) {
      code += alphabet[bytes[i] % alphabet.length];
    }
    return code;
  }

  registerUser({ displayName, gamertag }) {
    const id = crypto.randomUUID();
    const token = crypto.randomBytes(32).toString("hex");
    let friendCode = this.generateFriendCode();
    const existingCodes = new Set(Object.values(this.state.users).map((u) => u.friendCode));
    while (existingCodes.has(friendCode)) {
      friendCode = this.generateFriendCode();
    }

    const cleanName = String(displayName || gamertag || "Player").trim().slice(0, 32) || "Player";
    const cleanTag = String(gamertag || cleanName).trim().slice(0, 32) || cleanName;
    const now = Date.now();
    const user = {
      id,
      tokenHash: this.hashToken(token),
      displayName: cleanName,
      gamertag: cleanTag,
      friendCode,
      createdAt: now,
      lastSeenAt: now,
    };
    this.state.users[id] = user;
    this.scheduleSave();
    return { user: publicUser(user), token };
  }

  authenticateToken(token) {
    if (!token) return null;
    const hash = this.hashToken(token);
    for (const user of Object.values(this.state.users)) {
      if (user.tokenHash === hash) {
        user.lastSeenAt = Date.now();
        return user;
      }
    }
    return null;
  }

  updateUser(userId, patch) {
    const user = this.state.users[userId];
    if (!user) return null;
    if (typeof patch.displayName === "string" && patch.displayName.trim()) {
      user.displayName = patch.displayName.trim().slice(0, 32);
    }
    if (typeof patch.gamertag === "string" && patch.gamertag.trim()) {
      user.gamertag = patch.gamertag.trim().slice(0, 32);
    }
    user.lastSeenAt = Date.now();
    this.scheduleSave();
    return publicUser(user);
  }

  findUserByFriendCode(code) {
    const norm = String(code || "").trim().toUpperCase();
    if (!norm) return null;
    return Object.values(this.state.users).find((u) => u.friendCode.toUpperCase() === norm) || null;
  }

  publicUserById(userId) {
    const u = this.state.users[userId];
    return u ? publicUser(u) : null;
  }
}

export function publicUser(u) {
  return {
    id: u.id,
    displayName: u.displayName,
    gamertag: u.gamertag,
    friendCode: u.friendCode,
    lastSeenAt: u.lastSeenAt,
  };
}
