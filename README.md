# NetLanes

Multi-lane TCP networking mod for Minecraft (NeoForge 1.21.1).

NetLanes splits Minecraft play-phase traffic across up to four parallel TCP connections on the same server port (default `25565`). It is designed to mitigate TCP Head-of-Line (HoL) blocking and bufferbloat in large modpacks without requiring UDP or extra open ports.

## Problem

Minecraft sends all gameplay, chunk loading, block entity updates, and modded `CustomPayload` packets through a single Netty TCP channel. In large modpacks with hundreds of mods:

- A single dropped packet during chunk streaming or heavy NBT synchronization stalls the entire TCP stream until retransmission completes, spiking latency for combat, movement, and `KeepAlive`.
- Bursty mod traffic fills the socket send buffer, delaying small interactive packets behind megabytes of bulk data.
- Alternative transports based on UDP (such as RakNet or QUIC) often fail behind game-host firewalls, TCP-only proxies, or single-port NAT setups.

## Architecture

### Single-Port Multi-Lane TCP

Because a TCP connection is identified by `(clientIP, clientPort, serverIP, serverPort)`, the client opens up to three auxiliary TCP sockets to the same server port alongside the standard Minecraft connection:

| Lane ID | Name | Purpose | Socket Profile |
| :--- | :--- | :--- | :--- |
| `0` | `CRITICAL` | Primary vanilla connection: movement, combat, entity lifecycle, single-block updates, `KeepAlive`, and control payloads | Vanilla Netty pipeline |
| `1` | `WORLD` | Chunk batches, light updates, section block updates, and block entity data | `TCP_NODELAY=false`, 4ms flush coalescing |
| `2` | `MOD_INTERACTIVE` | Modded `CustomPayload` traffic below the traffic threshold | `TCP_NODELAY=true`, immediate flush |
| `3` | `MOD_BULK` | High-throughput modded `CustomPayload` traffic demoted automatically or pinned via config | `TCP_NODELAY=false`, 4ms flush coalescing |

### Handshake and Demultiplexing

1. The player connects normally on Lane 0. If both sides have NetLanes installed, the server generates a 32-byte authentication token and a 16-byte AES session key, sending them via `TunnelOfferPayload`.
2. The client opens auxiliary TCP connections to the same port and sends a 37-byte header: 4-byte magic (`NLN2`), 1-byte lane ID, and the 32-byte token.
3. `TunnelDemuxHandler` is injected at the head of incoming server pipelines. Non-matching connections (standard Minecraft clients) remove the handler immediately and proceed normally. Valid auxiliary sockets are detached from `ServerConnectionListener`, validated against the session token (and optionally source IP), acknowledged, and upgraded to the auxiliary pipeline.
4. Once auxiliary lanes attach, the server sends `TunnelActivatePayload` on Lane 0 and the client replies with `TunnelReadyPayload`, establishing the causal synchronization barrier.

### Encryption and Compression

- **Encryption:** Each auxiliary lane uses an independent `AES/CFB8/NoPadding` stream cipher with IVs derived via `SHA-256(sessionKey, laneId, direction)`.
- **Adaptive Compression:** Frames above the configured byte threshold are compressed with `zstd-jni` (bundled via `jarJar`), with automatic fallback to `zlib` if native Zstd is unavailable. If compression does not reduce frame size, the frame is sent raw.

### Dynamic Routing (Auto-Demotion)

`AutoDemotionRouter` tracks per-namespace (`mod_id`) packet rate and encoded byte rate in 1-second sliding windows.

- Mod payloads start on `MOD_INTERACTIVE`.
- When a namespace exceeds `autoDemotionBytesPerSecond` or `autoDemotionPacketsPerSecond`, its traffic is demoted to `MOD_BULK` for `autoPromotionCooldownSeconds`.
- Namespaces can be pinned to specific lanes via config or at runtime with `/netlanes pin`.

### Causal Ordering

To prevent out-of-order desyncs across lanes (for example, a mod payload arriving before an entity spawn or dimension change on Lane 0, or a namespace switching between `MOD_INTERACTIVE` and `MOD_BULK`):

- Every auxiliary frame carries a 32-byte `CausalHeader` containing `phaseEpoch`, `requiredLane0Seq`, `requiredWorldSeq`, `namespaceHash`, and `namespaceSeq`.
- `CausalReorderBuffer` holds out-of-order packets in O(1) `ArrayDeque` (for `WORLD`) and per-namespace `PriorityQueue` structures, using a fair lock and non-blocking `tryLock()` drains from Lane 0 so `CRITICAL` traffic is never stalled.
- A configurable `maxReorderHoldMs` timeout and lane-drop gap release prevent deadlocks if an auxiliary socket disconnects.

### Fallback and Recovery

- Clients without NetLanes connect normally on Lane 0.
- Singleplayer (`LocalChannel`) bypasses auxiliary tunnels automatically.
- If an auxiliary socket drops mid-session, traffic falls back to remaining active lanes or Lane 0, and the client attempts to reconnect the dropped lane after 3 seconds.

## Commands and Telemetry

### Server Commands (Permission Level 2)

- `/netlanes status [player]` - Displays active lanes, per-lane RTT/jitter, compression savings, and reorder queue depth.
- `/netlanes top [player]` - Lists the top 10 mod namespaces by bandwidth, packet rate, current lane, and demotion count.
- `/netlanes pin <namespace> <critical|world|interactive|bulk|auto>` - Overrides lane routing for a mod namespace at runtime.
- `/netlanes reload` - Reloads routing policy from `netlanes-server.toml` for all connected players.

### Client Commands

- `/nlclient hud` - Toggles the in-game telemetry overlay (active lanes, codec, bandwidth saved, per-lane RTT).
- `/nlclient status` - Prints client-side lane status, compression ratio, and reorder queue metrics in chat.

## Configuration

- **Server:** `world/serverconfig/netlanes-server.toml`
    - Enable/disable individual lanes (`worldLaneEnabled`, `modInteractiveLaneEnabled`, `modBulkLaneEnabled`).
    - `strictIpMatch`: Set to `false` if running behind a proxy or load balancer that alters source IPs across connections.
    - Compression mode (`ZSTD`, `ZLIB`, `NONE`), threshold, and level.
    - Auto-demotion thresholds, cooldowns, and pinned namespace lists.
- **Client:** `config/netlanes-client.toml`
    - Client toggle, connect timeout, auto-reconnect, HUD toggle/corner, and client-to-server routing thresholds.

## Building

Requires JDK 21.

```bash
git clone https://github.com/Niix-Dan/NetLanes.git
cd NetLanes
./gradlew build
```

The output JAR (with `zstd-jni` bundled) is generated at `build/libs/netlanes-1.1.0.jar`.

## Notes

- This project is published as a portfolio repository and is not actively maintained for Modrinth/CurseForge distribution.
- Reverse proxies (such as Velocity or BungeeCord) intercept TCP handshakes and will reject or misroute auxiliary `NLN2` sockets unless explicitly handled by a proxy companion plugin.

## License

This project is licensed under the GNU General Public License v3.0 (GPL-3.0). See the `LICENSE` file for details.