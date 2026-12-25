import http from "node:http";
import crypto from "node:crypto";
import express from "express";
import cors from "cors";
import { WebSocketServer, WebSocket } from "ws";
import { PersistentStore, publicUser } from "./lib/store.js";
import { buildProximitySnapshot, CURVES } from "./lib/proximity.js";

// Load simple .env values without extra dependencies
import fs from "node:fs";
import path from "node:path";
const envPath = path.resolve(".env");
if (fs.existsSync(envPath)) {
  for (const line of fs.readFileSync(envPath, "utf8").split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;
    const idx = trimmed.indexOf("=");
    if (idx > 0) {
      const k = trimmed.slice(0, idx).trim();
      const v = trimmed.slice(idx + 1).trim();
      if (!(k in process.env)) process.env[k] = v;
    }
  }
}

const PORT = Number(process.env.PORT || 8787);
const HOST = process.env.HOST || "0.0.0.0";
const DATA_FILE = process.env.DATA_FILE || "./data/store.json";
const BRIDGE_SECRET = process.env.BRIDGE_SECRET || "change-me-bedrock-bridge-secret";
const DEFAULT_PROXIMITY_RADIUS = Number(process.env.DEFAULT_PROXIMITY_RADIUS || 40);
const BRIDGE_STALE_TIMEOUT_MS = Number(process.env.BRIDGE_STALE_TIMEOUT_MS || 8000);

const STUN_URLS = (process.env.STUN_URLS || "stun:stun.l.google.com:19302,stun:stun1.l.google.com:19302")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);
const TURN_URL = process.env.TURN_URL || "";
const TURN_USERNAME = process.env.TURN_USERNAME || "";
const TURN_CREDENTIAL = process.env.TURN_CREDENTIAL || "";

const store = new PersistentStore(DATA_FILE);

// Runtime ephemeral state
const socketsByUser = new Map();       // userId -> Set<WebSocket>
const roomMembers = new Map();         // roomId -> Map<userId, { userId, displayName, gamertag, muted, deafened, speaking, team, joinedAt }>
const userCurrentRoom = new Map();     // userId -> roomId
const bridgePositions = new Map();     // lowercase playerName -> { playerName, x, y, z, dimension, team, serverName, updatedAt }
let lastBridgeHeartbeat = 0;
let lastBridgeServerName = null;

function buildIceServers() {
  const servers = STUN_URLS.map((url) => ({ urls: [url] }));
  if (TURN_URL) {
    servers.push({
      urls: [TURN_URL],
      username: TURN_USERNAME,
      credential: TURN_CREDENTIAL,
    });
  }
  return servers;
}

function sendJson(ws, payload) {
  if (ws && ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify(payload));
  }
}

function sendToUser(userId, payload) {
  const set = socketsByUser.get(userId);
  if (!set) return false;
  let sent = false;
  for (const ws of set) {
    if (ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify(payload));
      sent = true;
    }
  }
  return sent;
}

function isUserOnline(userId) {
  const set = socketsByUser.get(userId);
  if (!set) return false;
  for (const ws of set) {
    if (ws.readyState === WebSocket.OPEN) return true;
  }
  return false;
}

function getRoom(roomId) {
  return store.state.rooms.find((r) => r.id === roomId) || null;
}

function getMembersArray(roomId) {
  const map = roomMembers.get(roomId);
  return map ? Array.from(map.values()) : [];
}

function broadcastToRoom(roomId, payload, excludeUserId = null) {
  const map = roomMembers.get(roomId);
  if (!map) return;
  for (const userId of map.keys()) {
    if (excludeUserId && userId === excludeUserId) continue;
    sendToUser(userId, payload);
  }
}

function roomDto(room) {
  const members = getMembersArray(room.id);
  const now = Date.now();
  const bridgeActive = now - lastBridgeHeartbeat <= BRIDGE_STALE_TIMEOUT_MS;
  return {
    ...room,
    participantCount: members.length,
    participants: members,
    bridgeActive: room.proximityEnabled && bridgeActive,
    bridgeServerName: bridgeActive ? lastBridgeServerName : null,
  };
}

function getFriendIds(userId) {
  const ids = new Set();
  for (const f of store.state.friendships) {
    if (f.status !== "ACCEPTED") continue;
    if (f.fromId === userId) ids.add(f.toId);
    if (f.toId === userId) ids.add(f.fromId);
  }
  return ids;
}

function notifyFriendsPresence(userId) {
  const online = isUserOnline(userId);
  const roomId = userCurrentRoom.get(userId) || null;
  const room = roomId ? getRoom(roomId) : null;
  for (const fid of getFriendIds(userId)) {
    sendToUser(fid, {
      type: "presence_update",
      userId,
      online,
      currentRoomId: roomId,
      currentRoomName: room?.name || null,
      timestamp: Date.now(),
    });
  }
}

function broadcastRoomProximity(roomId) {
  const room = getRoom(roomId);
  if (!room) return;
  const members = getMembersArray(roomId);
  if (members.length === 0) return;

  const snapshot = buildProximitySnapshot(
    members,
    bridgePositions,
    {
      proximityEnabled: room.proximityEnabled,
      maxRadius: room.proximityRadius || DEFAULT_PROXIMITY_RADIUS,
      curve: room.curve || "LINEAR",
      teamChannelOnly: room.teamChannelOnly || false,
      staleTimeoutMs: BRIDGE_STALE_TIMEOUT_MS,
    },
    Date.now()
  );

  for (const m of members) {
    sendToUser(m.userId, {
      type: "proximity_update",
      roomId,
      bridgeActive: snapshot.bridgeActive,
      activeBridgePeers: snapshot.activeBridgePeers,
      maxRadius: room.proximityRadius || DEFAULT_PROXIMITY_RADIUS,
      curve: room.curve || "LINEAR",
      teamChannelOnly: Boolean(room.teamChannelOnly),
      selfPosition: snapshot.positions[m.userId] || null,
      peers: snapshot.pairs[m.userId] || {},
      peerPositions: snapshot.positions,
      timestamp: snapshot.timestamp,
    });
  }
}

function removeUserFromCurrentRoom(userId) {
  const prevRoomId = userCurrentRoom.get(userId);
  if (!prevRoomId) return;
  const map = roomMembers.get(prevRoomId);
  if (map) {
    map.delete(userId);
    broadcastToRoom(prevRoomId, {
      type: "peer_left",
      roomId: prevRoomId,
      userId,
      participants: Array.from(map.values()),
    });
    if (map.size === 0) {
      roomMembers.delete(prevRoomId);
    } else {
      broadcastRoomProximity(prevRoomId);
    }
  }
  userCurrentRoom.delete(userId);
  notifyFriendsPresence(userId);
}

// ---------- Express HTTP API ----------
const app = express();
app.use(cors());
app.use(express.json({ limit: "256kb" }));

function requireAuth(req, res, next) {
  const authHeader = req.headers.authorization || "";
  const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  const user = store.authenticateToken(token);
  if (!user) {
    return res.status(401).json({ error: "unauthorized", message: "Invalid or missing bearer token" });
  }
  req.user = user;
  next();
}

function requireBridgeAuth(req, res, next) {
  const authHeader = req.headers.authorization || "";
  const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  const expected = Buffer.from(BRIDGE_SECRET);
  const actual = Buffer.from(token);
  if (expected.length !== actual.length || !crypto.timingSafeEqual(expected, actual)) {
    return res.status(401).json({ error: "unauthorized_bridge", message: "Invalid bridge secret" });
  }
  next();
}

app.get("/api/health", (_req, res) => {
  const now = Date.now();
  const bridgeActive = now - lastBridgeHeartbeat <= BRIDGE_STALE_TIMEOUT_MS;
  res.json({
    ok: true,
    service: "bedrockcraft-voice-server",
    version: "1.0.0",
    uptimeSec: Math.round(process.uptime()),
    activeRooms: roomMembers.size,
    onlineUsers: Array.from(socketsByUser.values()).filter((s) => s.size > 0).length,
    bridgeActive,
    bridgeServerName: bridgeActive ? lastBridgeServerName : null,
    iceServers: buildIceServers(),
    timestamp: now,
  });
});

// Registration & profile
app.post("/api/auth/register", (req, res) => {
  const { displayName, gamertag } = req.body || {};
  const result = store.registerUser({ displayName, gamertag });
  res.status(201).json({
    ...result,
    iceServers: buildIceServers(),
  });
});

app.get("/api/auth/me", requireAuth, (req, res) => {
  res.json({ user: publicUser(req.user), iceServers: buildIceServers() });
});

app.patch("/api/auth/me", requireAuth, (req, res) => {
  const updated = store.updateUser(req.user.id, req.body || {});
  res.json({ user: updated });
});

// Rooms
app.get("/api/rooms", requireAuth, (req, res) => {
  const rooms = store.state.rooms
    .filter((r) => r.isPublic || r.ownerId === req.user.id || (roomMembers.get(r.id)?.has(req.user.id) ?? false))
    .map(roomDto);
  res.json({ rooms });
});

app.post("/api/rooms", requireAuth, (req, res) => {
  const body = req.body || {};
  const name = String(body.name || "").trim().slice(0, 48);
  if (!name) return res.status(400).json({ error: "Room name is required" });

  const room = {
    id: crypto.randomUUID(),
    name,
    code: store.generateRoomCode(),
    ownerId: req.user.id,
    isPublic: body.isPublic !== false,
    proximityEnabled: Boolean(body.proximityEnabled),
    proximityRadius: Math.max(5, Math.min(200, Number(body.proximityRadius || DEFAULT_PROXIMITY_RADIUS))),
    curve: CURVES.has(body.curve) ? body.curve : "LINEAR",
    teamChannelOnly: Boolean(body.teamChannelOnly),
    maxParticipants: Math.max(2, Math.min(32, Number(body.maxParticipants || 16))),
    createdAt: Date.now(),
  };
  store.state.rooms.push(room);
  store.scheduleSave();
  res.status(201).json({ room: roomDto(room) });
});

app.get("/api/rooms/by-code/:code", requireAuth, (req, res) => {
  const code = String(req.params.code || "").trim().toUpperCase();
  const room = store.state.rooms.find((r) => r.code.toUpperCase() === code || r.id === req.params.code);
  if (!room) return res.status(404).json({ error: "Room not found" });
  res.json({ room: roomDto(room) });
});

app.patch("/api/rooms/:roomId", requireAuth, (req, res) => {
  const room = getRoom(req.params.roomId);
  if (!room) return res.status(404).json({ error: "Room not found" });
  if (room.ownerId !== "system" && room.ownerId !== req.user.id) {
    return res.status(403).json({ error: "Only room owner can update settings" });
  }
  const body = req.body || {};
  if (typeof body.proximityEnabled === "boolean") room.proximityEnabled = body.proximityEnabled;
  if (Number.isFinite(body.proximityRadius)) {
    room.proximityRadius = Math.max(5, Math.min(200, Number(body.proximityRadius)));
  }
  if (CURVES.has(body.curve)) room.curve = body.curve;
  if (typeof body.teamChannelOnly === "boolean") room.teamChannelOnly = body.teamChannelOnly;
  store.scheduleSave();
  broadcastRoomProximity(room.id);
  res.json({ room: roomDto(room) });
});

app.delete("/api/rooms/:roomId", requireAuth, (req, res) => {
  const idx = store.state.rooms.findIndex((r) => r.id === req.params.roomId);
  if (idx === -1) return res.status(404).json({ error: "Room not found" });
  const room = store.state.rooms[idx];
  if (room.ownerId !== req.user.id) {
    return res.status(403).json({ error: "Only room owner can delete this room" });
  }
  for (const uid of Array.from(roomMembers.get(room.id)?.keys() || [])) {
    sendToUser(uid, { type: "room_closed", roomId: room.id });
    removeUserFromCurrentRoom(uid);
  }
  store.state.rooms.splice(idx, 1);
  store.scheduleSave();
  res.json({ deleted: true });
});

// Friends
app.get("/api/friends", requireAuth, (req, res) => {
  const list = [];
  for (const f of store.state.friendships) {
    if (f.fromId !== req.user.id && f.toId !== req.user.id) continue;
    const otherId = f.fromId === req.user.id ? f.toId : f.fromId;
    const other = store.publicUserById(otherId);
    if (!other) continue;
    const roomId = f.status === "ACCEPTED" ? userCurrentRoom.get(otherId) || null : null;
    const room = roomId ? getRoom(roomId) : null;
    list.push({
      friendshipId: f.id,
      direction: f.fromId === req.user.id ? "OUTGOING" : "INCOMING",
      status: f.status,
      user: other,
      online: f.status === "ACCEPTED" ? isUserOnline(otherId) : false,
      currentRoomId: roomId,
      currentRoomName: room?.name || null,
      createdAt: f.createdAt,
    });
  }
  res.json({ friends: list });
});

app.post("/api/friends/request", requireAuth, (req, res) => {
  const { friendCode } = req.body || {};
  const target = store.findUserByFriendCode(friendCode);
  if (!target) return res.status(404).json({ error: "Player with this friend code was not found" });
  if (target.id === req.user.id) return res.status(400).json({ error: "You cannot add yourself" });

  const existing = store.state.friendships.find(
    (f) => (f.fromId === req.user.id && f.toId === target.id) || (f.fromId === target.id && f.toId === req.user.id)
  );
  if (existing) {
    if (existing.status === "ACCEPTED") {
      return res.status(409).json({ error: "Already friends" });
    }
    if (existing.toId === req.user.id) {
      existing.status = "ACCEPTED";
      store.scheduleSave();
      sendToUser(target.id, { type: "friend_accepted", user: publicUser(req.user) });
      return res.json({ status: "ACCEPTED", user: publicUser(target) });
    }
    return res.status(409).json({ error: "Friend request already pending" });
  }

  const record = {
    id: crypto.randomUUID(),
    fromId: req.user.id,
    toId: target.id,
    status: "PENDING",
    createdAt: Date.now(),
  };
  store.state.friendships.push(record);
  store.scheduleSave();

  sendToUser(target.id, {
    type: "friend_request",
    friendshipId: record.id,
    fromUser: publicUser(req.user),
    timestamp: record.createdAt,
  });

  res.status(201).json({ friendship: record, user: publicUser(target) });
});

app.post("/api/friends/:friendshipId/accept", requireAuth, (req, res) => {
  const record = store.state.friendships.find((f) => f.id === req.params.friendshipId);
  if (!record || record.toId !== req.user.id) {
    return res.status(404).json({ error: "Friend request not found" });
  }
  record.status = "ACCEPTED";
  store.scheduleSave();
  sendToUser(record.fromId, { type: "friend_accepted", user: publicUser(req.user) });
  res.json({ status: "ACCEPTED" });
});

app.delete("/api/friends/:friendshipId", requireAuth, (req, res) => {
  const idx = store.state.friendships.findIndex(
    (f) => f.id === req.params.friendshipId && (f.fromId === req.user.id || f.toId === req.user.id)
  );
  if (idx === -1) return res.status(404).json({ error: "Friendship not found" });
  store.state.friendships.splice(idx, 1);
  store.scheduleSave();
  res.json({ deleted: true });
});

// Invites
app.post("/api/invites", requireAuth, (req, res) => {
  const { toUserId, roomId } = req.body || {};
  const target = store.state.users[toUserId];
  const room = getRoom(roomId);
  if (!target || !room) return res.status(404).json({ error: "Target user or room not found" });

  const invite = {
    id: crypto.randomUUID(),
    fromId: req.user.id,
    fromName: req.user.displayName,
    toId: target.id,
    roomId: room.id,
    roomName: room.name,
    roomCode: room.code,
    createdAt: Date.now(),
    read: false,
  };
  store.state.invites.push(invite);
  if (store.state.invites.length > 500) store.state.invites.splice(0, store.state.invites.length - 500);
  store.scheduleSave();

  sendToUser(target.id, { type: "voice_invite", invite });
  res.status(201).json({ invite });
});

app.get("/api/invites", requireAuth, (req, res) => {
  const invites = store.state.invites.filter((i) => i.toId === req.user.id).slice(-50).reverse();
  res.json({ invites });
});

// Groups
app.get("/api/groups", requireAuth, (req, res) => {
  const groups = store.state.groups
    .filter((g) => g.memberIds.includes(req.user.id))
    .map((g) => ({
      ...g,
      members: g.memberIds.map((id) => store.publicUserById(id)).filter(Boolean),
    }));
  res.json({ groups });
});

app.post("/api/groups", requireAuth, (req, res) => {
  const { name, memberIds = [] } = req.body || {};
  const cleanName = String(name || "").trim().slice(0, 48);
  if (!cleanName) return res.status(400).json({ error: "Group name is required" });

  const uniqueMembers = Array.from(
    new Set([req.user.id, ...memberIds.filter((id) => Boolean(store.state.users[id]))])
  );
  const room = {
    id: crypto.randomUUID(),
    name: `${cleanName} Voice`,
    code: store.generateRoomCode(),
    ownerId: req.user.id,
    isPublic: false,
    proximityEnabled: false,
    proximityRadius: DEFAULT_PROXIMITY_RADIUS,
    curve: "LINEAR",
    teamChannelOnly: false,
    maxParticipants: 16,
    createdAt: Date.now(),
  };
  store.state.rooms.push(room);

  const group = {
    id: crypto.randomUUID(),
    name: cleanName,
    ownerId: req.user.id,
    memberIds: uniqueMembers,
    roomId: room.id,
    createdAt: Date.now(),
  };
  store.state.groups.push(group);
  store.scheduleSave();

  for (const uid of uniqueMembers) {
    if (uid !== req.user.id) {
      sendToUser(uid, { type: "group_added", group });
    }
  }
  res.status(201).json({ group: { ...group, members: uniqueMembers.map((id) => store.publicUserById(id)).filter(Boolean) } });
});

// Direct messages
app.get("/api/messages/:peerId", requireAuth, (req, res) => {
  const peerId = req.params.peerId;
  const messages = store.state.messages
    .filter(
      (m) =>
        !m.groupId &&
        ((m.fromId === req.user.id && m.toId === peerId) || (m.fromId === peerId && m.toId === req.user.id))
    )
    .slice(-100);
  res.json({ messages });
});

app.post("/api/messages", requireAuth, (req, res) => {
  const { toId, text } = req.body || {};
  const cleanText = String(text || "").trim().slice(0, 1000);
  if (!toId || !store.state.users[toId]) return res.status(404).json({ error: "Recipient not found" });
  if (!cleanText) return res.status(400).json({ error: "Message text is required" });

  const msg = {
    id: crypto.randomUUID(),
    fromId: req.user.id,
    fromName: req.user.displayName,
    toId,
    groupId: null,
    text: cleanText,
    createdAt: Date.now(),
  };
  store.state.messages.push(msg);
  if (store.state.messages.length > 2000) store.state.messages.splice(0, store.state.messages.length - 2000);
  store.scheduleSave();

  sendToUser(toId, { type: "direct_message", message: msg });
  sendToUser(req.user.id, { type: "direct_message", message: msg });
  res.status(201).json({ message: msg });
});

// Minecraft Bedrock Dedicated Server Proximity Bridge Endpoint
app.post("/api/bridge/positions", requireBridgeAuth, (req, res) => {
  const { serverName, players } = req.body || {};
  if (!Array.isArray(players)) {
    return res.status(400).json({ error: "players array is required" });
  }
  const now = Date.now();
  lastBridgeHeartbeat = now;
  lastBridgeServerName = String(serverName || "Bedrock Server").slice(0, 64);

  let updatedCount = 0;
  for (const p of players) {
    if (!p || !p.name || !Number.isFinite(p.x) || !Number.isFinite(p.y) || !Number.isFinite(p.z)) continue;
    bridgePositions.set(String(p.name).toLowerCase(), {
      playerName: String(p.name),
      x: Number(p.x),
      y: Number(p.y),
      z: Number(p.z),
      dimension: String(p.dimension || "minecraft:overworld"),
      team: p.team ? String(p.team) : null,
      serverName: lastBridgeServerName,
      updatedAt: now,
    });
    updatedCount += 1;
  }

  // Push updated proximity gains to every active room with proximity enabled
  for (const roomId of roomMembers.keys()) {
    const room = getRoom(roomId);
    if (room?.proximityEnabled) {
      broadcastRoomProximity(roomId);
    }
  }

  res.json({ ok: true, updatedCount, timestamp: now });
});

app.get("/api/bridge/status", requireAuth, (_req, res) => {
  const now = Date.now();
  const active = now - lastBridgeHeartbeat <= BRIDGE_STALE_TIMEOUT_MS;
  const players = [];
  for (const pos of bridgePositions.values()) {
    if (now - pos.updatedAt <= BRIDGE_STALE_TIMEOUT_MS) {
      players.push({
        name: pos.playerName,
        dimension: pos.dimension,
        team: pos.team,
        updatedAt: pos.updatedAt,
      });
    }
  }
  res.json({
    active,
    serverName: active ? lastBridgeServerName : null,
    lastHeartbeat: lastBridgeHeartbeat || null,
    playersOnline: players.length,
    players,
  });
});

// ---------- WebSocket Signaling Server ----------
const server = http.createServer(app);
const wss = new WebSocketServer({ server, path: "/ws" });

wss.on("connection", (ws, req) => {
  const url = new URL(req.url, `http://${req.headers.host || "localhost"}`);
  const token = url.searchParams.get("token") || "";
  const user = store.authenticateToken(token);

  if (!user) {
    sendJson(ws, { type: "error", message: "Unauthorized WebSocket token" });
    ws.close(4001, "Unauthorized");
    return;
  }

  if (!socketsByUser.has(user.id)) socketsByUser.set(user.id, new Set());
  socketsByUser.get(user.id).add(ws);

  sendJson(ws, {
    type: "welcome",
    user: publicUser(user),
    iceServers: buildIceServers(),
    timestamp: Date.now(),
  });
  notifyFriendsPresence(user.id);

  ws.isAlive = true;
  ws.on("pong", () => { ws.isAlive = true; });

  ws.on("message", (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString("utf8"));
    } catch {
      sendJson(ws, { type: "error", message: "Invalid JSON payload" });
      return;
    }

    switch (msg.type) {
      case "ping":
        sendJson(ws, { type: "pong", timestamp: Date.now() });
        break;

      case "join_room": {
        const room = getRoom(msg.roomId) || store.state.rooms.find((r) => r.code === String(msg.roomCode || "").toUpperCase());
        if (!room) {
          sendJson(ws, { type: "error", message: "Room not found" });
          return;
        }
        removeUserFromCurrentRoom(user.id);
        if (!roomMembers.has(room.id)) roomMembers.set(room.id, new Map());
        const map = roomMembers.get(room.id);
        if (map.size >= (room.maxParticipants || 16)) {
          sendJson(ws, { type: "error", message: "Room is full" });
          return;
        }

        const existingPeers = Array.from(map.values());
        const member = {
          userId: user.id,
          displayName: user.displayName,
          gamertag: msg.gamertag ? String(msg.gamertag).slice(0, 32) : user.gamertag,
          muted: Boolean(msg.muted),
          deafened: Boolean(msg.deafened),
          speaking: false,
          team: msg.team ? String(msg.team).slice(0, 32) : null,
          joinedAt: Date.now(),
        };
        map.set(user.id, member);
        userCurrentRoom.set(user.id, room.id);

        sendJson(ws, {
          type: "room_joined",
          room: roomDto(room),
          self: member,
          peers: existingPeers,
          iceServers: buildIceServers(),
        });

        broadcastToRoom(
          room.id,
          {
            type: "peer_joined",
            roomId: room.id,
            peer: member,
            participants: Array.from(map.values()),
          },
          user.id
        );
        broadcastRoomProximity(room.id);
        notifyFriendsPresence(user.id);
        break;
      }

      case "leave_room":
        removeUserFromCurrentRoom(user.id);
        sendJson(ws, { type: "room_left", timestamp: Date.now() });
        break;

      case "voice_state": {
        const roomId = userCurrentRoom.get(user.id);
        if (!roomId) return;
        const member = roomMembers.get(roomId)?.get(user.id);
        if (!member) return;
        if (typeof msg.muted === "boolean") member.muted = msg.muted;
        if (typeof msg.deafened === "boolean") member.deafened = msg.deafened;
        if (typeof msg.speaking === "boolean") member.speaking = member.muted ? false : msg.speaking;
        if (typeof msg.team === "string" || msg.team === null) member.team = msg.team ? String(msg.team).slice(0, 32) : null;
        broadcastToRoom(roomId, {
          type: "peer_state",
          roomId,
          peer: member,
        });
        if ("team" in msg) broadcastRoomProximity(roomId);
        break;
      }

      // WebRTC Signaling Relay (Offer / Answer / ICE Candidate)
      case "rtc_offer":
      case "rtc_answer":
      case "rtc_ice": {
        const roomId = userCurrentRoom.get(user.id);
        const targetId = msg.targetUserId;
        if (!roomId || !targetId) return;
        const targetInRoom = roomMembers.get(roomId)?.has(targetId);
        if (!targetInRoom) return;
        sendToUser(targetId, {
          type: msg.type,
          roomId,
          fromUserId: user.id,
          sdp: msg.sdp,
          candidate: msg.candidate,
          sdpMid: msg.sdpMid,
          sdpMLineIndex: msg.sdpMLineIndex,
        });
        break;
      }

      case "direct_message": {
        const { toId, text } = msg;
        const cleanText = String(text || "").trim().slice(0, 1000);
        if (!toId || !store.state.users[toId] || !cleanText) return;
        const dm = {
          id: crypto.randomUUID(),
          fromId: user.id,
          fromName: user.displayName,
          toId,
          groupId: null,
          text: cleanText,
          createdAt: Date.now(),
        };
        store.state.messages.push(dm);
        if (store.state.messages.length > 2000) store.state.messages.splice(0, store.state.messages.length - 2000);
        store.scheduleSave();
        sendToUser(toId, { type: "direct_message", message: dm });
        sendJson(ws, { type: "direct_message", message: dm });
        break;
      }

      default:
        sendJson(ws, { type: "error", message: `Unknown message type: ${msg.type}` });
    }
  });

  ws.on("close", () => {
    const set = socketsByUser.get(user.id);
    if (set) {
      set.delete(ws);
      if (set.size === 0) {
        socketsByUser.delete(user.id);
        removeUserFromCurrentRoom(user.id);
        notifyFriendsPresence(user.id);
      }
    }
  });
});

// Keepalive ping & stale bridge cleanup every 10s
const interval = setInterval(() => {
  for (const ws of wss.clients) {
    if (!ws.isAlive) {
      ws.terminate();
      continue;
    }
    ws.isAlive = false;
    ws.ping();
  }
  const now = Date.now();
  for (const [key, pos] of bridgePositions.entries()) {
    if (now - pos.updatedAt > BRIDGE_STALE_TIMEOUT_MS * 3) {
      bridgePositions.delete(key);
    }
  }
}, 10000);

wss.on("close", () => clearInterval(interval));

server.listen(PORT, HOST, () => {
  console.log(`[BedrockCraft Voice Server] Listening on http://${HOST}:${PORT} (WS /ws)`);
  if (BRIDGE_SECRET === "change-me-bedrock-bridge-secret") {
    console.warn("[WARN] BRIDGE_SECRET is using the default value. Set BRIDGE_SECRET in .env before exposing publicly.");
  }
});
