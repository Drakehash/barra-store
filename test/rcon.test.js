"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const net = require("net");
const { makeRconRunner } = require("../server.js");

/** Minimal Minecraft RCON server: auth + command, replies via a handler. */
function fakeRcon(password, handler) {
  const received = [];
  const server = net.createServer((sock) => {
    let buf = Buffer.alloc(0);
    const send = (id, type, body) => {
      const b = Buffer.from(body, "utf8"); const out = Buffer.alloc(14 + b.length);
      out.writeInt32LE(10 + b.length, 0); out.writeInt32LE(id, 4); out.writeInt32LE(type, 8); b.copy(out, 12);
      sock.write(out);
    };
    sock.on("data", (d) => {
      buf = Buffer.concat([buf, d]);
      while (buf.length >= 4 && buf.length >= buf.readInt32LE(0) + 4) {
        const len = buf.readInt32LE(0); const id = buf.readInt32LE(4); const type = buf.readInt32LE(8);
        const body = buf.slice(12, 4 + len - 2).toString("utf8"); buf = buf.slice(4 + len);
        if (type === 3) send(body === password ? id : -1, 2, "");
        else if (type === 2) { received.push(body); send(id, 0, handler(body)); }
      }
    });
    sock.on("error", () => {});
  });
  return new Promise((r) => server.listen(0, "127.0.0.1", () => r({ server, received, port: server.address().port })));
}

test("RCON runner sends every command and succeeds on a normal reply", async () => {
  const f = await fakeRcon("pw", () => "[LP] Set barracosmetics.x to true for CromHaz in context global.");
  const run = makeRconRunner({ RCON_HOST: "127.0.0.1", RCON_PORT: String(f.port), RCON_PASSWORD: "pw" });
  await run(["lp user CromHaz permission set a true", "lp user CromHaz permission set b true"]);
  assert.deepEqual(f.received, ["lp user CromHaz permission set a true", "lp user CromHaz permission set b true"]);
  f.server.close();
});

test("RCON runner fails when LuckPerms can't find the player", async () => {
  const f = await fakeRcon("pw", () => "[LP] A user for Nobody could not be found.");
  const run = makeRconRunner({ RCON_HOST: "127.0.0.1", RCON_PORT: String(f.port), RCON_PASSWORD: "pw" });
  await assert.rejects(run(["lp user Nobody permission set a true"]), /could not be found/);
  f.server.close();
});

test("RCON runner fails on a wrong password", async () => {
  const f = await fakeRcon("right", () => "ok");
  const run = makeRconRunner({ RCON_HOST: "127.0.0.1", RCON_PORT: String(f.port), RCON_PASSWORD: "wrong" });
  await assert.rejects(run(["list"]));
  f.server.close();
});
