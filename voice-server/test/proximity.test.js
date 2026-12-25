import test from "node:test";
import assert from "node:assert/strict";
import { computeProximityGain, buildProximitySnapshot, distance3D } from "../lib/proximity.js";

test("distance3D computes Euclidean block distance", () => {
  assert.equal(distance3D({ x: 0, y: 0, z: 0 }, { x: 3, y: 4, z: 0 }), 5);
});

test("computeProximityGain full gain within reference distance", () => {
  const res = computeProximityGain(
    { x: 0, y: 64, z: 0, dimension: "minecraft:overworld" },
    { x: 2, y: 64, z: 1, dimension: "minecraft:overworld" },
    { maxRadius: 40, referenceDistance: 4, curve: "LINEAR" }
  );
  assert.equal(res.gain, 1);
  assert.equal(res.audible, true);
  assert.equal(res.reason, "within_reference");
});

test("computeProximityGain silences beyond maxRadius", () => {
  const res = computeProximityGain(
    { x: 0, y: 64, z: 0, dimension: "minecraft:overworld" },
    { x: 50, y: 64, z: 0, dimension: "minecraft:overworld" },
    { maxRadius: 40, referenceDistance: 4, curve: "LINEAR" }
  );
  assert.equal(res.gain, 0);
  assert.equal(res.audible, false);
  assert.equal(res.reason, "out_of_range");
});

test("computeProximityGain isolates dimensions", () => {
  const res = computeProximityGain(
    { x: 0, y: 64, z: 0, dimension: "minecraft:overworld" },
    { x: 0, y: 64, z: 0, dimension: "minecraft:nether" },
    { maxRadius: 40 }
  );
  assert.equal(res.gain, 0);
  assert.equal(res.audible, false);
  assert.equal(res.reason, "different_dimension");
});

test("computeProximityGain team channel overrides distance", () => {
  const sameTeam = computeProximityGain(
    { x: 0, y: 0, z: 0, dimension: "minecraft:overworld", team: "red" },
    { x: 9999, y: 0, z: 0, dimension: "minecraft:nether", team: "red" },
    { teamChannelOnly: true }
  );
  const diffTeam = computeProximityGain(
    { x: 0, y: 0, z: 0, dimension: "minecraft:overworld", team: "red" },
    { x: 1, y: 0, z: 0, dimension: "minecraft:overworld", team: "blue" },
    { teamChannelOnly: true }
  );
  assert.equal(sameTeam.gain, 1);
  assert.equal(diffTeam.gain, 0);
});

test("buildProximitySnapshot falls back honestly when bridge coordinates are missing", () => {
  const members = [
    { userId: "u1", gamertag: "Steve", team: null },
    { userId: "u2", gamertag: "Alex", team: null },
  ];
  const snapshot = buildProximitySnapshot(members, new Map(), { proximityEnabled: true, maxRadius: 40 }, 10000);
  assert.equal(snapshot.bridgeActive, false);
  assert.equal(snapshot.pairs.u1.u2.reason, "awaiting_coordinates");
  assert.equal(snapshot.pairs.u1.u2.gain, 1);
});

test("buildProximitySnapshot computes attenuation with fresh bridge coordinates", () => {
  const now = 50000;
  const members = [
    { userId: "u1", gamertag: "Steve", team: null },
    { userId: "u2", gamertag: "Alex", team: null },
  ];
  const positions = new Map([
    ["steve", { x: 0, y: 64, z: 0, dimension: "minecraft:overworld", updatedAt: now - 100 }],
    ["alex", { x: 22, y: 64, z: 0, dimension: "minecraft:overworld", updatedAt: now - 100 }],
  ]);
  const snapshot = buildProximitySnapshot(
    members,
    positions,
    { proximityEnabled: true, maxRadius: 40, referenceDistance: 4, curve: "LINEAR", staleTimeoutMs: 8000 },
    now
  );
  assert.equal(snapshot.bridgeActive, true);
  assert.equal(snapshot.pairs.u1.u2.distance, 22);
  assert.equal(snapshot.pairs.u1.u2.gain, 0.5);
  assert.equal(snapshot.pairs.u1.u2.audible, true);
});
