# Delphi Legacy Network Session Flow — Client/Server Phase Map

Date: 2026-12-02
Reference: `lzxsz/MIR2` under `GameOfMir/MirClient`, `GameOfMir/DBServer`

## Why this matters

The original client is not one TCP connection that stays attached to one generic game server. In the normal (non-one-click) path, the client advances through distinct connection roles. The Android implementation must preserve the logical server/session phases even if an embedded Android server later hosts those services in one process.

## 1. Client connection state machine

`ClMain.pas` tracks `g_ConnectionStep` with phases visible in the connection callbacks:
- `cnsLogin`: initial login/authentication endpoint;
- `cnsSelChr`: selected character-server endpoint;
- `cnsReSelChr`: character re-selection/re-query path;
- `cnsPlay`: actual game/run-server endpoint.

The source also has a one-click mode that can multiplex some transitions on an existing socket. That is a special path; it must not be mistaken for the normal multi-endpoint flow.

## 2. Normal multi-endpoint flow

### Phase A — Login endpoint and server list

1. The client connects while `g_ConnectionStep = cnsLogin`. On socket connect it switches to `stLogin`.
2. `TLoginScene` submits credentials through `TfrmMain.SendLogin`.
3. `SendLogin` constructs a `TDefaultMessage` with `CM_IDPASSWORD` and appends `EncodeString(uid + '/' + passwd)`.
4. On `SM_PASSOK_SELECTSERVER`, `ClientGetPasswordOK` decodes the returned server list and status values (up to six entries in this code path), as well as account/IP time quota fields.
5. `ClientGetSelectServer` hides the login dialog and displays the server-selection dialog.
6. Selecting a server calls `SendSelectServer`, which sends `CM_SELECTSERVER` plus the selected server name.

### Phase B — Character endpoint and character operations

1. On `SM_SELECTSERVER_OK`, `ClientGetPasswdSuccess` decodes a character-server address, port and certification value.
2. In the normal path it closes the login socket, waits, sets `cnsSelChr`, and connects to that returned address/port.
3. When that socket connects in `cnsSelChr`, `CSocketConnect` calls `LoginScene.OpenLoginDoor` and enables the character-query wait timer. This is the source-level position of the ten-frame login door transition: after server selection/authentication has returned the character endpoint, before the character-selection stage.
4. The client queries characters with `CM_QUERYCHR` and the encoded `LoginId/Certification` payload.
5. Character creation sends `CM_NEWCHR` plus encoded `account/name/hair/job/sex`; character selection sends `CM_SELCHR` plus encoded `LoginId/characterName`.
6. The DBServer `UsrSoc.DeCodeUserMsg` dispatches `CM_QUERYCHR`, `CM_NEWCHR`, `CM_DELCHR` and `CM_SELCHR`. The new/delete/select handlers check the account/IP/session tuple with `FrmIDSoc.CheckSession`; character creation validates names and the two-character account limit, then writes the character records.

### Phase C — Run/game endpoint and notice

1. After character selection, the client receives a run-server address/port through `ClientGetStartPlay`.
2. In the normal path it closes the character socket, sets `cnsPlay`, and connects to the run server.
3. When the run-server socket connects in `cnsPlay`, the client clears transient bag/chat state, changes to `stLoginNotice`, and calls `SendRunLogin`.
4. `SendRunLogin` sends the login ID, character name, certification, client version and run-login code.
5. The notice confirmation path is a distinct client/server message (`CM_LOGINNOTICEOK` appears in the client source); it must not be conflated with character selection or the initial run-server connection.
6. Only after the run-server login/notice handshake is complete should the client proceed to the play-world state and accept authoritative map/actor data.

## 3. Protocol implications

- The legacy message body is not a raw binary header. `DEFBLOCKSIZE = 16` is the encoded header-text length. `TDefaultMessage` itself is 12 bytes (`Recog:Int32`, `Ident:Word`, `Param:Word`, `Tag:Word`, `Series:Word`); `EncodeMessage` applies the legacy 6-bit packing to those bytes (six-bit values are emitted as characters offset by `0x3C`), and `DecodeMessage` reverses it. A compile-time `ENDECODEMODE=NEWMODE` branch additionally applies mask/XOR transforms, so the exact build configuration and constants must be captured before implementing a compatible codec. The message-specific encoded payload is concatenated immediately after those 16 encoded header characters. The socket layer must still preserve complete message boundaries; this source excerpt alone does not justify treating each arbitrary TCP read as one message.
- The message identifiers carry phase semantics: `CM_IDPASSWORD=2001`, `CM_ADDNEWUSER=2002`, `CM_QUERYCHR=100`, `CM_NEWCHR=101`, `CM_SELCHR=103`, `CM_SELECTSERVER=104`, `CM_LOGINNOTICEOK=1018`, etc. `SendLogin` sends `EncodeMessage(CM_IDPASSWORD) + EncodeString(uid + '/' + passwd)`; `SendSelectServer` sends the encoded server name; `SendNewChr` sends account/name/hair/job/sex; `SendRunLogin` sends an encoded `**account/character/certification/clientVersion/runLoginCode` string.
- The normal flow returns routing data (server address/port and certification) from one phase to the next. A single local TCP service that answers `ping/register/login` does not reproduce that routing/session behavior.
- The DBServer's session checks show that account authentication and character operations are tied to a session/certification, not just an account ID in each request. For example, `QueryChr` decodes `sessionId/account`, checks the account/IP/session tuple, returns character records (maximum two in this branch), and the character creation/select handlers also validate the session. Selecting a character returns `SM_STARTPLAY` plus the encoded game-server route; the DBServer marks the session as in-play.
- jootm2's single persistent WebSocket is a good architectural example for a modern unified runtime, but it intentionally has a different transport and simplified topology. If Android embeds all legacy roles in one process, model them as separate logical services/endpoints behind one session coordinator; do not erase their state transitions.

## 4. Android implementation mapping

| Legacy phase | Android logical service | Required client event |
|---|---|---|
| Login endpoint | Login/Auth service | connect → login screen → auth result |
| Server list | Server directory / realm registry | authenticated server list with status |
| Character endpoint | Character service | routed connect/session → gate animation → query/create/select character |
| Run endpoint | World/game service | routed connect/session → run login → notice confirmation |
| Play world | World snapshot + simulation | validated map, actor and movement state |

The first single-player build may implement these logical services in one embedded process and one database, but each phase must remain independently testable. The same interfaces can later route to separate LAN/private-server endpoints.

## 5. Remaining source work before claiming protocol compatibility

- Trace the server-side login/auth response generation for `SM_PASSOK_SELECTSERVER` and `SM_SELECTSERVER_OK`.
- Trace `CM_LOGINNOTICEOK` handling and the exact transition to the first world snapshot.
- Complete the exact 6-bit codec configuration (`ENDECODEMODE`, `USECODE`, mask table/constants), `TUserEntry`/`TUserEntryAdd` binary layouts, socket message boundary rules, and all response field semantics from `Grobal2.pas` / `EDcode.pas` / shared server codec units.
- Compare those protocol definitions with the user's target private server/version. The open-source branch is a reference, not proof that a specific private server speaks the same revision.

## 6. Evidence boundary

This note is based on source paths and routines named above. It does not claim the current Android TCP protocol is compatible, nor that the Android prototype has implemented these phases. The latest emulator smoke still shows the diagnostic UI and local test-only TCP service.
