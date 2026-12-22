# Dualgate

Licensed players join as usual, unlicensed players join with a password  

English | [Русский](README.ru.md)

> The mod is in alpha, config, commands and behavior may change between versions

## Features
- **Hybrid auth** - the server stays on `online-mode=true`, licensed players join as usual and never see a password
- **Password** - an unlicensed player sets a password in a dialog on the first join and types it on the next ones, before entering the world
- **Licensed stays licensed** - once a name turns out licensed it never gets the password dialog again
- **Mojang down** - unlicensed players with a password still get in, new names wait until Mojang is back
- **Registration** - only names added with `/dualgate allow`, the whitelist entry is added for you, or any free name if the whitelist is off
- **Sessions** - join again from the same address within 2 hours and skip the password
- **Lockouts** - 3 wrong passwords lock the name for 5 minutes, each repeat within a day doubles it
- **Encryption** - an unlicensed player's connection is encrypted just like a licensed one
- **Migration** - bought a license? `/dualgate migrate` moves inventory, stats, advancements and [Ledger](https://modrinth.com/mod/ledger) records to it
- **Prefix** - unlicensed players get a `*` before their name in chat and the tab list
- **Languages** - dialogs follow the client language, English and Russian built in

<details>
<summary>Commands</summary>

Players
- `/password change` changes the password
- `/password logout` ends the session and disconnects

Admins (permission level 3)
- `/dualgate allow <name>` lets a name register and adds it to the whitelist
- `/dualgate disallow <name>` takes the permission back
- `/dualgate reset <name>` wipes the password, the player sets a new one on the next join
- `/dualgate migrate <name> [licensed uuid] [force]` moves an unlicensed player and their whitelist entry to the licensed account, both have to be offline. The uuid can be skipped if the same name has already joined with a license. If the licensed account has played here, add `force`: its files go to `dualgate/backups/` and get replaced. Data from other mods like Open Parties and Claims stays behind
- `/dualgate session revoke <name>` ends an unlicensed player's session
- `/dualgate list` shows accounts and names that can register
- `/dualgate reload` rereads the config and texts

</details>
<details>
<summary>Config</summary>

`config/dualgate.json` on the server - unlicensed players on or off, open registration, login timeout, wrong password limits and lockouts, password length, hash iterations, sessions, unlicensed prefix, fallback language, path to the Ledger database  
For Ledger set `ledgerDatabasePath` to `world/ledger.sqlite`, the path starts from the server folder  
Accounts live in `dualgate/accounts.json` in the server folder  
To change a text or add a language put just the keys you need into `config/dualgate/lang/<code>.json`, like `de.json`

</details>
<details>
<summary>Security</summary>

- The mod weakens `online-mode`, an unlicensed account is only as safe as its password
- Unlicensed names are case sensitive, `Steve` and `steve` are different players
- Passwords are stored as salted PBKDF2-HMAC-SHA256 hashes and never hit the log, but the dialog shows the password while you type it
- Encryption hides the password from sniffing but not from an active man in the middle, an unlicensed player can't verify the server
- Sessions and lockouts go by IP, behind CGNAT, a shared VPN or playit without PROXY protocol players share an address, so set `isIpSessionEnabled` to `false` there
- Mojang API lookups are capped at 10 a minute per address
- An unlicensed player can't kick an online player by joining with the same name

</details>

## Requirements

| minecraft | fabric loader | fabric api | java |
|-|-|-|-|
| 26.4      | 0.20.1+       | 0.169.3+   | 25+  |

The mod and [Fabric API](https://modrinth.com/mod/fabric-api) are needed on the server only, clients need nothing  
`online-mode=true`, with `online-mode=false` the mod just sits idle  
`enforce-secure-profile=false`, otherwise unlicensed players can't chat since they have no profile keys to sign messages with  
With `white-list=true` (the 26.4 default) unlicensed players also need a whitelist entry, `/dualgate allow` adds it, so open registration needs `white-list=false`  
Build with `./gradlew build collectJars`, jar in `build/libs/`

## Feedback
For bugs, ideas or any other questions, [open an issue](https://github.com/senzifox/dualgate/issues) or [dm me](https://senzi.dev)

## Credits
Copyright (c) 2026 senzifox, [GPL-3.0](LICENSE)
