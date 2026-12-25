/**
 * Pure spatial proximity calculation utilities shared between the voice server
 * and automated tests. Matches the Android client fallback math 1:1.
 */

export const CURVES = new Set(["LINEAR", "INVERSE", "EXPONENTIAL"]);

/**
 * Euclidean 3D distance in Minecraft blocks (meters).
 */
export function distance3D(a, b) {
  const dx = a.x - b.x;
  const dy = a.y - b.y;
  const dz = a.z - b.z;
  return Math.sqrt(dx * dx + dy * dy + dz * dz);
}

/**
 * Computes normalized audio gain [0.0, 1.0] for listener receiving speaker.
 *
 * @param {object} listenerPos - { x, y, z, dimension, team }
 * @param {object} speakerPos  - { x, y, z, dimension, team }
 * @param {object} options     - { maxRadius, referenceDistance, curve, teamChannelOnly }
 * @returns {{ gain: number, distance: number|null, audible: boolean, reason: string }}
 */
export function computeProximityGain(listenerPos, speakerPos, options = {}) {
  const maxRadius = Number.isFinite(options.maxRadius) ? Math.max(1, options.maxRadius) : 40;
  const refDist = Number.isFinite(options.referenceDistance)
    ? Math.max(0.5, Math.min(options.referenceDistance, maxRadius - 0.5))
    : Math.min(4, maxRadius * 0.15);
  const curve = CURVES.has(options.curve) ? options.curve : "LINEAR";
  const teamChannelOnly = Boolean(options.teamChannelOnly);

  if (teamChannelOnly) {
    if (!listenerPos?.team || listenerPos.team !== speakerPos?.team) {
      return { gain: 0, distance: null, audible: false, reason: "different_team" };
    }
    return { gain: 1, distance: null, audible: true, reason: "same_team_channel" };
  }

  if (!listenerPos || !speakerPos) {
    return { gain: 1, distance: null, audible: true, reason: "missing_coordinates" };
  }

  // Players in different dimensions (overworld / nether / the_end) cannot hear each other
  if (listenerPos.dimension && speakerPos.dimension && listenerPos.dimension !== speakerPos.dimension) {
    return { gain: 0, distance: null, audible: false, reason: "different_dimension" };
  }

  const dist = distance3D(listenerPos, speakerPos);
  if (dist >= maxRadius) {
    return { gain: 0, distance: round2(dist), audible: false, reason: "out_of_range" };
  }
  if (dist <= refDist) {
    return { gain: 1, distance: round2(dist), audible: true, reason: "within_reference" };
  }

  const normalized = (dist - refDist) / (maxRadius - refDist); // 0..1
  let gain;
  switch (curve) {
    case "INVERSE":
      // Smooth inverse-distance rolloff clamped cleanly to 0 at maxRadius
      gain = (1 - normalized) / (1 + 2.5 * normalized);
      break;
    case "EXPONENTIAL":
      gain = Math.pow(1 - normalized, 2.2);
      break;
    case "LINEAR":
    default:
      gain = 1 - normalized;
      break;
  }

  gain = Math.max(0, Math.min(1, round3(gain)));
  return { gain, distance: round2(dist), audible: gain > 0.005, reason: "in_range" };
}

/**
 * Evaluates full proximity matrix for peers inside a voice room.
 * Only applies attenuation when fresh bridge coordinates exist for BOTH peers.
 *
 * @param {Array<{userId: string, gamertag?: string, team?: string|null}>} members
 * @param {Map<string, object>} positionsByName - lowercase gamertag -> { x, y, z, dimension, updatedAt }
 * @param {object} roomOptions
 * @param {number} nowMs
 */
export function buildProximitySnapshot(members, positionsByName, roomOptions = {}, nowMs = Date.now()) {
  const staleAfterMs = roomOptions.staleTimeoutMs ?? 8000;
  const resolvePos = (member) => {
    if (!member) return null;
    const byTag = member.gamertag ? positionsByName.get(member.gamertag.toLowerCase()) : null;
    const byId = positionsByName.get(member.userId.toLowerCase());
    const pos = byTag || byId;
    if (!pos) return null;
    if (nowMs - pos.updatedAt > staleAfterMs) return null;
    return { ...pos, team: member.team || pos.team || null };
  };

  let activeBridgePeers = 0;
  const resolved = new Map();
  for (const m of members) {
    const p = resolvePos(m);
    if (p) activeBridgePeers += 1;
    resolved.set(m.userId, p);
  }

  const bridgeActive = activeBridgePeers > 0;
  const pairs = {}; // pairs[listenerUserId][speakerUserId] = { gain, distance, audible, reason }

  for (const listener of members) {
    pairs[listener.userId] = {};
    const lPos = resolved.get(listener.userId);
    for (const speaker of members) {
      if (listener.userId === speaker.userId) continue;
      const sPos = resolved.get(speaker.userId);

      if (roomOptions.proximityEnabled === false) {
        pairs[listener.userId][speaker.userId] = {
          gain: 1,
          distance: null,
          audible: true,
          reason: "group_mode",
        };
        continue;
      }

      if (roomOptions.teamChannelOnly) {
        pairs[listener.userId][speaker.userId] = computeProximityGain(
          { team: listener.team || lPos?.team || null },
          { team: speaker.team || sPos?.team || null },
          roomOptions
        );
        continue;
      }

      if (!lPos || !sPos) {
        // Honest fallback: never claim proximity active for peers without real coordinates
        pairs[listener.userId][speaker.userId] = {
          gain: 1,
          distance: null,
          audible: true,
          reason: "awaiting_coordinates",
        };
      } else {
        pairs[listener.userId][speaker.userId] = computeProximityGain(lPos, sPos, roomOptions);
      }
    }
  }

  return {
    bridgeActive,
    activeBridgePeers,
    totalMembers: members.length,
    positions: Object.fromEntries(
      members.map((m) => [
        m.userId,
        resolved.get(m.userId)
          ? {
              x: round2(resolved.get(m.userId).x),
              y: round2(resolved.get(m.userId).y),
              z: round2(resolved.get(m.userId).z),
              dimension: resolved.get(m.userId).dimension,
              team: resolved.get(m.userId).team,
            }
          : null,
      ])
    ),
    pairs,
    timestamp: nowMs,
  };
}

function round2(v) {
  return Math.round(v * 100) / 100;
}

function round3(v) {
  return Math.round(v * 1000) / 1000;
}
