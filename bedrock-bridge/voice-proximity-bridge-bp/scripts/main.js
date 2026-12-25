import { world, system } from "@minecraft/server";
import { http, HttpRequest, HttpRequestMethod, HttpHeader } from "@minecraft/server-net";

/**
 * BedrockCraft Proximity Voice Bridge (Bedrock Dedicated Server)
 *
 * Reads real player coordinates, dimension ID, and optional team tag (prefix "team:")
 * and POSTs snapshots to your self-hosted BedrockCraft Voice Server every SYNC_INTERVAL_TICKS.
 *
 * IMPORTANT: Requires Bedrock Dedicated Server (BDS) with Beta APIs enabled AND
 * "@minecraft/server-net" allowed in config/default/permissions.json.
 * Stock Android single-player clients do NOT expose @minecraft/server-net to external apps.
 */

const CONFIG = {
  // Replace with your deployed voice server URL (HTTPS recommended for remote servers)
  VOICE_SERVER_URL: "http://127.0.0.1:8787/api/bridge/positions",
  // Must match BRIDGE_SECRET in voice-server/.env
  BRIDGE_SECRET: "change-me-bedrock-bridge-secret",
  SERVER_NAME: "My Bedrock SMP",
  // 10 ticks = 0.5 seconds (20 ticks = 1 second). Lower = smoother attenuation, higher = less HTTP overhead.
  SYNC_INTERVAL_TICKS: 10,
  // Tag players with "/tag Steve add team:red" to enable team radio channels
  TEAM_TAG_PREFIX: "team:",
};

let inFlight = false;
let lastErrorLogTick = -1000;

async function pushPositionsSnapshot() {
  if (inFlight) return;
  const allPlayers = world.getAllPlayers();
  if (allPlayers.length === 0) return;

  const players = allPlayers.map((player) => {
    const loc = player.location;
    const tags = player.getTags();
    const teamTag = tags.find((t) => t.startsWith(CONFIG.TEAM_TAG_PREFIX));
    return {
      name: player.name,
      x: Math.round(loc.x * 100) / 100,
      y: Math.round(loc.y * 100) / 100,
      z: Math.round(loc.z * 100) / 100,
      dimension: player.dimension.id,
      team: teamTag ? teamTag.slice(CONFIG.TEAM_TAG_PREFIX.length) : null,
    };
  });

  const req = new HttpRequest(CONFIG.VOICE_SERVER_URL);
  req.method = HttpRequestMethod.Post;
  req.headers = [
    new HttpHeader("Content-Type", "application/json"),
    new HttpHeader("Authorization", `Bearer ${CONFIG.BRIDGE_SECRET}`),
  ];
  req.body = JSON.stringify({
    serverName: CONFIG.SERVER_NAME,
    players,
  });
  req.timeout = 4;

  inFlight = true;
  try {
    const res = await http.request(req);
    if (res.status < 200 || res.status >= 300) {
      logThrottled(`Bridge HTTP error ${res.status}: ${res.body}`);
    }
  } catch (err) {
    logThrottled(`Bridge request failed: ${err}`);
  } finally {
    inFlight = false;
  }
}

function logThrottled(message) {
  const nowTick = system.currentTick;
  if (nowTick - lastErrorLogTick >= 200) {
    lastErrorLogTick = nowTick;
    console.warn(`[BedrockCraftVoiceBridge] ${message}`);
  }
}

system.runInterval(() => {
  void pushPositionsSnapshot();
}, CONFIG.SYNC_INTERVAL_TICKS);

console.warn(
  `[BedrockCraftVoiceBridge] Started. Syncing every ${CONFIG.SYNC_INTERVAL_TICKS} ticks to ${CONFIG.VOICE_SERVER_URL}`
);
